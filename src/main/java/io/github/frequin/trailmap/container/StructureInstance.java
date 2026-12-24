package io.github.frequin.trailmap.container;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** One structure of the world, identified by its dimension, its structure key and the chunk it starts in. */
public record StructureInstance(ResourceKey<Level> dimension, ResourceKey<Structure> structure, ChunkPos startChunk) {

	/** The structure that has a piece at this position, if any. If several overlap there, one of them. */
	public static Optional<StructureInstance> at(ServerLevel level, BlockPos pos) {
		StructureStart start = level.structureManager().getStructureWithPieceAt(pos, structure -> true);
		if (!start.isValid()) {
			return Optional.empty();
		}
		return level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getResourceKey(start.getStructure())
			.map(structure -> new StructureInstance(level.dimension(), structure, start.getChunkPos()));
	}
}
