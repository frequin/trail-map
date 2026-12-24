package io.github.frequin.trailmap.domain.search;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;

import io.github.frequin.trailmap.domain.Clock;
import io.github.frequin.trailmap.domain.InstanceKey;

/**
 * Finds the nearest Instance of any searchable Structure, across all their
 * placements, by exact horizontal distance from the origin.
 *
 * <p>Candidates of every placement are merged in one min-heap. The first
 * candidate popped that holds an Instance is the nearest one. Visited and
 * Skipped Instances are set aside by key before any presence test. The search
 * runs in steps under a time budget given by the caller; a step also ends when
 * the nearest candidate's chunk has yet to load (see {@link #isWaiting()}).
 */
public final class NearestFirstSearch<P> {

	private record Source<P>(P placement, List<String> structureIds, CandidateSource candidates) {
	}

	private record Entry<P>(long distanceSq, Candidate candidate, String structureId, P placement) {
	}

	private final WorldPort<P> world;
	private final SearchRequest request;
	private final Clock clock;
	private final long maxRadiusSq;
	private final List<Source<P>> sources = new ArrayList<>();
	private final PriorityQueue<Entry<P>> heap = new PriorityQueue<>(Comparator.comparingLong(Entry::distanceSq));
	private final Set<InstanceKey> seen = new HashSet<>();
	/** Nearest candidate, already popped, whose chunk is loading. */
	private Entry<P> pending;
	private int visitedIgnored;
	private int skippedIgnored;
	private SearchResult result;

	public NearestFirstSearch(WorldPort<P> world, SearchRequest request, Clock clock) {
		this.world = world;
		this.request = request;
		this.clock = clock;
		this.maxRadiusSq = (long) request.maxRadius() * request.maxRadius();

		Map<P, List<String>> structuresByPlacement = new LinkedHashMap<>();
		for (String structureId : request.structureIds().stream().sorted().toList()) {
			for (P placement : world.placements(request.dimension(), structureId)) {
				structuresByPlacement.computeIfAbsent(placement, p -> new ArrayList<>()).add(structureId);
			}
		}
		structuresByPlacement.forEach((placement, structureIds) -> sources.add(new Source<>(placement, structureIds, world.candidates(request.dimension(), placement, request.origin()))));
	}

	public SearchRequest request() {
		return request;
	}

	/**
	 * Advances the search. Always does at least one unit of work (one batch of
	 * candidates produced, or one candidate examined), then stops before the next
	 * one once {@code budgetNanos} has elapsed, or once it waits for a chunk.
	 *
	 * @return the result once the search has ended, empty while it goes on
	 */
	public Optional<SearchResult> step(long budgetNanos) {
		if (result != null) {
			return Optional.of(result);
		}
		long start = clock.nanoTime();
		do {
			if (pending != null || !pullBatch()) {
				result = examineNextCandidate();
			}
		} while (result == null && pending == null && clock.nanoTime() - start < budgetNanos);
		return Optional.ofNullable(result);
	}

	/** Stops the search; it ends as {@link SearchResult.Cancelled} unless it had already ended. */
	public void cancel() {
		if (result == null) {
			result = new SearchResult.Cancelled();
		}
		heap.clear();
		pending = null;
	}

	public boolean isDone() {
		return result != null;
	}

	/** Whether the last step ended because a chunk is loading: another step on the same tick would be wasted. */
	public boolean isWaiting() {
		return pending != null;
	}

	private SearchResult examineNextCandidate() {
		if (pending != null) {
			return test(pending);
		}
		Entry<P> entry = heap.poll();
		if (entry == null) {
			return new SearchResult.NothingFound(request.dimension(), request.maxRadius(), visitedIgnored, skippedIgnored);
		}
		InstanceKey key = keyOf(entry);
		if (!seen.add(key)) {
			return null;
		}
		if (request.visited().contains(key)) {
			visitedIgnored++;
			return null;
		}
		if (request.skipped().contains(key)) {
			skippedIgnored++;
			return null;
		}
		return test(entry);
	}

	private SearchResult test(Entry<P> entry) {
		Presence presence = world.presence(request.dimension(), entry.structureId(), entry.placement(), entry.candidate().chunk());
		pending = presence == Presence.PENDING ? entry : null;
		return presence == Presence.PRESENT ? new SearchResult.Found(keyOf(entry), entry.candidate().locatePos()) : null;
	}

	private InstanceKey keyOf(Entry<P> entry) {
		return new InstanceKey(request.dimension(), entry.structureId(), entry.candidate().chunk());
	}

	/**
	 * Pulls one batch from a source that can still produce a candidate nearer than the heap's top.
	 *
	 * @return false if there is no such source: the heap's top is then the nearest candidate left
	 */
	private boolean pullBatch() {
		double nearestQueued = heap.isEmpty() ? Double.POSITIVE_INFINITY : heap.peek().distanceSq();
		for (Source<P> source : sources) {
			double bound = source.candidates().nextLowerBound();
			if (bound <= request.maxRadius() && bound * bound <= nearestQueued) {
				for (Candidate candidate : source.candidates().nextBatch()) {
					long distanceSq = candidate.locatePos().distanceSq(request.origin());
					if (distanceSq <= maxRadiusSq) {
						for (String structureId : source.structureIds()) {
							heap.add(new Entry<>(distanceSq, candidate, structureId, source.placement()));
						}
					}
				}
				return true;
			}
		}
		return false;
	}

}
