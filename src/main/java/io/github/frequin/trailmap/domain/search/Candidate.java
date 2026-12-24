package io.github.frequin.trailmap.domain.search;

import io.github.frequin.trailmap.domain.BlockXZ;
import io.github.frequin.trailmap.domain.ChunkCoord;

/**
 * A chunk where a placement may start a structure.
 *
 * @param chunk     the candidate start chunk
 * @param locatePos the position shown on the map if a structure starts there
 */
public record Candidate(ChunkCoord chunk, BlockXZ locatePos) {
}
