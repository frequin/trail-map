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
 * Structures of the Overworld for a search in the gametest world, which generates none: one structure per id.
 * Their chunks do not load, so the search lasts, until {@link #finishLoading()}.
 */
final class FakeStructures implements WorldPort<String> {

	private final Map<String, ChunkCoord> startChunks;
	private boolean loaded;

	FakeStructures(Map<String, ChunkCoord> startChunks) {
		this.startChunks = startChunks;
	}

	void finishLoading() {
		loaded = true;
	}

	@Override
	public List<String> placements(String structureId) {
		return startChunks.containsKey(structureId) ? List.of(structureId) : List.of();
	}

	@Override
	public CandidateSource candidates(String placement, BlockXZ origin) {
		return new FixedCandidates(List.of(startChunks.get(placement)), ChunkCoord::minBlock);
	}

	@Override
	public Presence presence(String structureId, String placement, ChunkCoord chunk) {
		return loaded ? Presence.PRESENT : Presence.PENDING;
	}

}
