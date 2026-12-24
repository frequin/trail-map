package io.github.frequin.trailmap.domain;

/**
 * Identifies one Instance: the dimension it is in, its Structure and the chunk
 * its structure start sits in.
 *
 * @param dimension   dimension id, e.g. {@code minecraft:overworld}
 * @param structureId Structure registry id, e.g. {@code minecraft:village_plains}
 * @param startChunk  chunk of the structure start
 */
public record InstanceKey(String dimension, String structureId, ChunkCoord startChunk) {
}
