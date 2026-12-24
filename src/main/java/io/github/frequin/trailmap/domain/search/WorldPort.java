package io.github.frequin.trailmap.domain.search;

import java.util.List;

import io.github.frequin.trailmap.domain.BlockXZ;
import io.github.frequin.trailmap.domain.ChunkCoord;

/**
 * What the search needs to know about one dimension of a world. Implemented by the Minecraft
 * adapter from the chunk generator, and by fakes in tests.
 *
 * @param <P> the adapter's placement type, one placement being one Structure Type. Placements are compared with
 *            {@code equals}: structures sharing a placement are searched together.
 */
public interface WorldPort<P> {

	/** Placements that can generate a structure; empty if none. */
	List<P> placements(String structureId);

	/**
	 * Candidate positions of a placement, produced lazily by increasing distance
	 * from {@code origin} (see {@link CandidateSource}).
	 */
	CandidateSource candidates(P placement, BlockXZ origin);

	/**
	 * Whether the structure starts at the candidate chunk. Must not
	 * wait for a chunk to load or generate: it answers {@link Presence#PENDING}
	 * until the chunk is there.
	 */
	Presence presence(String structureId, P placement, ChunkCoord chunk);

}
