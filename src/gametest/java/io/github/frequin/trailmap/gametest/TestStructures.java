package io.github.frequin.trailmap.gametest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.BuriedTreasurePieces.BuriedTreasurePiece;

/** Structures for tests: the gametest world generates none, so they are written in the chunk data as world generation does. */
final class TestStructures {

	private TestStructures() {
	}

	/**
	 * Runs {@code action} while {@code structure} exists with one piece of a single block at each of the {@code pieces}
	 * (relative positions), then restores the chunk data.
	 */
	static <T> T inStructure(GameTestHelper helper, ResourceKey<Structure> structure, List<BlockPos> pieces, Supplier<T> action) {
		return inStructure(helper, structure, ChunkPos.containing(helper.absolutePos(pieces.getFirst())), pieces, action);
	}

	/** Same, for a structure that starts in the given chunk, wherever its pieces are. */
	static <T> T inStructure(GameTestHelper helper, ResourceKey<Structure> structure, ChunkPos startChunk, List<BlockPos> pieces, Supplier<T> action) {
		ServerLevel level = helper.getLevel();
		Structure value = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(structure).value();
		List<BlockPos> positions = pieces.stream().map(helper::absolutePos).toList();
		StructureStart start = new StructureStart(value, startChunk, 0,
				new PiecesContainer(positions.stream().<StructurePiece>map(BuriedTreasurePiece::new).toList()));

		List<Runnable> restore = new ArrayList<>();
		ChunkAccess holder = level.getChunk(startChunk.x(), startChunk.z());
		Map<Structure, StructureStart> starts = new HashMap<>(holder.getAllStarts());
		restore.add(() -> holder.setAllStarts(starts));
		holder.setStartForStructure(value, start);
		BoundingBox box = BoundingBox.encapsulatingPositions(positions).orElseThrow();
		for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
			for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
				ChunkAccess chunk = level.getChunk(x, z);
				Map<Structure, LongSet> references = new HashMap<>();
				chunk.getAllReferences().forEach((key, chunks) -> references.put(key, new LongOpenHashSet(chunks)));
				restore.add(() -> chunk.setAllReferences(references));
				chunk.addReferenceForStructure(value, startChunk.pack());
			}
		}
		try {
			return action.get();
		} finally {
			restore.forEach(Runnable::run);
		}
	}
}
