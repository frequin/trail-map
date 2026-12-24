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
import java.util.random.RandomGenerator;

import io.github.frequin.trailmap.domain.Clock;
import io.github.frequin.trailmap.domain.InstanceKey;

/**
 * Finds the nearest Instance of each of the nearest Structure Types, by exact
 * horizontal distance from the origin, and draws one of them at random.
 *
 * <p>A placement is a Structure Type. Candidates of every placement are merged
 * in one min-heap. The first candidate of a placement popped that holds an
 * Instance is its nearest one: the placement becomes a Candidate Type and is no
 * longer searched. The search ends once it has enough Candidate Types, or
 * nothing left to examine. Looted and targeted Instances are set aside by key
 * before any presence test. The search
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
	private final RandomGenerator random;
	private final long maxRadiusSq;
	private final List<Source<P>> sources = new ArrayList<>();
	private final PriorityQueue<Entry<P>> heap = new PriorityQueue<>(Comparator.comparingLong(Entry::distanceSq));
	/** Candidates already examined. A chunk that one placement rejects may be accepted by another. */
	private final Set<Entry<P>> seen = new HashSet<>();
	/** Nearest candidate, already popped, whose chunk is loading. */
	private Entry<P> pending;
	/** The nearest Instance of each Candidate Type found so far. */
	private final Map<P, SearchResult.Found> candidateTypes = new LinkedHashMap<>();
	private SearchResult result;

	public NearestFirstSearch(WorldPort<P> world, SearchRequest request, Clock clock, RandomGenerator random) {
		this.world = world;
		this.request = request;
		this.clock = clock;
		this.random = random;
		this.maxRadiusSq = (long) request.maxRadius() * request.maxRadius();
		begin();
	}

	private void begin() {
		sources.clear();
		heap.clear();
		seen.clear();
		candidateTypes.clear();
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
			return !candidateTypes.isEmpty() ? draw() : new SearchResult.NothingFound(request.dimension(), request.maxRadius());
		}
		if (candidateTypes.containsKey(entry.placement())) {
			return null;
		}
		return seen.add(entry) && !representsAnotherType(entry) ? test(entry) : null;
	}

	/** Whether the structure is already the nearest one of another Structure Type, whose placement it shares. */
	private boolean representsAnotherType(Entry<P> entry) {
		InstanceKey key = keyOf(entry);
		return candidateTypes.values().stream().anyMatch(found -> found.instance().equals(key));
	}

	private SearchResult test(Entry<P> entry) {
		// Asked again each time: the Instance may have been looted or targeted while its chunk was loading.
		if (request.unavailable().test(keyOf(entry))) {
			pending = null;
			return null;
		}
		Presence presence = world.presence(request.dimension(), entry.structureId(), entry.placement(), entry.candidate().chunk());
		pending = presence == Presence.PENDING ? entry : null;
		if (presence != Presence.PRESENT) {
			return null;
		}
		candidateTypes.put(entry.placement(), new SearchResult.Found(keyOf(entry), entry.candidate().locatePos()));
		sources.removeIf(source -> source.placement().equals(entry.placement()));
		return candidateTypes.size() == request.candidateTypes() ? draw() : null;
	}

	/** Draws the Destination, each Candidate Type having the same chance. */
	private SearchResult draw() {
		if (candidateTypes.values().stream().anyMatch(found -> request.unavailable().test(found.instance()))) {
			// Looted or targeted since it was found. The next one of its type may be farther than other types: search again.
			begin();
			return null;
		}
		List<SearchResult.Found> found = List.copyOf(candidateTypes.values());
		return found.get(random.nextInt(found.size()));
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
