package io.github.frequin.trailmap.domain;

/**
 * Identifies one structure of the world: the dimension it is in, its registry id
 * and the chunk its structure start sits in.
 *
 * @param dimension   dimension id, e.g. {@code minecraft:overworld}
 * @param structureId structure registry id, e.g. {@code minecraft:village_plains}
 * @param startChunk  chunk of the structure start
 */
public record StructureKey(String dimension, String structureId, ChunkCoord startChunk) {
}
