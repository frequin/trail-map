package io.github.frequin.trailmap.gametest;

import java.util.List;
import java.util.Map;

import io.github.frequin.trailmap.domain.BlockXZ;
import io.github.frequin.trailmap.domain.ChunkCoord;
import io.github.frequin.trailmap.domain.search.CandidateSource;
import io.github.frequin.trailmap.domain.search.FixedCandidates;
import io.github.frequin.trailmap.domain.search.Presence;
import io.github.frequin.trailmap.domain.search.WorldPort;

/**
 * Structures of the Overworld for a search in the gametest world, which generates none: one Instance per structure id.
 * Their chunks do not load, so the search lasts, until {@link #finishLoading()}.
 */
final class FakeStructures implements WorldPort<String> {

	private final Map<String, ChunkCoord> instances;
	private boolean loaded;

	FakeStructures(Map<String, ChunkCoord> instances) {
		this.instances = instances;
	}

	void finishLoading() {
		loaded = true;
	}

	@Override
	public List<String> placements(String dimension, String structureId) {
		return instances.containsKey(structureId) ? List.of(structureId) : List.of();
	}

	@Override
	public CandidateSource candidates(String dimension, String placement, BlockXZ origin) {
		return new FixedCandidates(origin, List.of(instances.get(placement)), ChunkCoord::minBlock);
	}

	@Override
	public Presence presence(String dimension, String structureId, String placement, ChunkCoord chunk) {
		return loaded ? Presence.PRESENT : Presence.PENDING;
	}

}
