package io.github.frequin.trailmap.gametest;

import static io.github.frequin.trailmap.gametest.OpeningGameTests.NOTHING_FOUND;
import static io.github.frequin.trailmap.gametest.OpeningGameTests.SEARCH_TICKS;
import static io.github.frequin.trailmap.gametest.OpeningGameTests.assertKept;
import static io.github.frequin.trailmap.gametest.OpeningGameTests.assertLeadsTo;
import static io.github.frequin.trailmap.gametest.OpeningGameTests.isTranslation;
import static io.github.frequin.trailmap.gametest.OpeningGameTests.use;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.SavedDataStorage;

import io.github.frequin.trailmap.domain.ChunkCoord;
import io.github.frequin.trailmap.memory.StructureMemory;

/** Looted and targeted structures: no Trail Map leads to them, whoever the player is. */
public class MemoryGameTests {

	private static final String VILLAGE = "minecraft:village_plains";
	private static final String VILLAGE_NAME = "structure.minecraft.village_plains";
	private static final String IGLOO = "minecraft:igloo";
	private static final String IGLOO_NAME = "structure.minecraft.igloo";

	@GameTest
	public void aStructureTargetedByAMapIsNeverTheDestinationOfAnother(GameTestHelper helper) {
		TestPlayer first = TestPlayer.holdingTrailMap(helper);
		TestPlayer second = TestPlayer.holdingTrailMap(helper, first.position());
		use(first, Map.of(VILLAGE, first.chunkEast(40))).finishLoading();

		helper.startSequence()
			.thenIdle(SEARCH_TICKS)
			.thenExecute(() -> {
				assertLeadsTo(helper, first.getMainHandItem(), VILLAGE_NAME, first.chunkEast(40));
				// The structure stays targeted without its map.
				first.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				use(second, Map.of(VILLAGE, first.chunkEast(40), IGLOO, first.chunkEast(60))).finishLoading();
			})
			.thenIdle(SEARCH_TICKS)
			.thenExecute(() -> assertLeadsTo(helper, second.getMainHandItem(), IGLOO_NAME, first.chunkEast(60)))
			.thenSucceed();
	}

	@GameTest
	public void twoSearchesAtTheSameTimeLeadToDifferentStructures(GameTestHelper helper) {
		TestPlayer first = TestPlayer.holdingTrailMap(helper);
		TestPlayer second = TestPlayer.holdingTrailMap(helper, first.position());
		Map<String, ChunkCoord> startChunks = Map.of(VILLAGE, first.chunkEast(40), IGLOO, first.chunkEast(60));
		FakeStructures forFirst = use(first, startChunks);
		FakeStructures forSecond = use(second, startChunks);

		helper.startSequence()
			.thenIdle(SEARCH_TICKS)
			.thenExecute(() -> {
				forFirst.finishLoading();
				forSecond.finishLoading();
			})
			.thenIdle(SEARCH_TICKS)
			.thenExecute(() -> {
				assertLeadToBoth(helper, first, second, VILLAGE_NAME, first.chunkEast(40), IGLOO_NAME, first.chunkEast(60));
			})
			.thenSucceed();
	}

	@GameTest
	public void aSearchThatOpensNoMapTargetsNothing(GameTestHelper helper) {
		TestPlayer putAway = TestPlayer.holdingTrailMap(helper);
		TestPlayer gone = TestPlayer.holdingTrailMap(helper, putAway.position());
		TestPlayer tooFar = TestPlayer.holdingTrailMap(helper, putAway.position().add(-2500, 0, 0));
		TestPlayer last = TestPlayer.holdingTrailMap(helper, putAway.position());
		Map<String, ChunkCoord> village = Map.of(VILLAGE, putAway.chunkEast(40));
		FakeStructures forPutAway = use(putAway, village);
		FakeStructures forGone = use(gone, village);
		use(tooFar, village).finishLoading();
		putAway.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		gone.setServerLevel(helper.getLevel().getServer().getLevel(Level.NETHER));
		forPutAway.finishLoading();
		forGone.finishLoading();

		helper.startSequence()
			.thenIdle(SEARCH_TICKS)
			.thenExecute(() -> {
				assertKept(helper, tooFar, NOTHING_FOUND);
				use(last, village).finishLoading();
			})
			.thenIdle(SEARCH_TICKS)
			.thenExecute(() -> assertLeadsTo(helper, last.getMainHandItem(), VILLAGE_NAME, putAway.chunkEast(40)))
			.thenSucceed();
	}

	/** One container is enough, whether its loot holds something or not, and whether or not a Trail Map was drawn. */
	@GameTest
	public void aStructureIsLootedOnceAContainerHasGeneratedItsLootEvenWithoutAnyItem(GameTestHelper helper) {
		assertLootingSetsAside(helper, () -> ContainerGameTests.unpackedTimes(helper, Blocks.CHEST, "trail_map-gametest:nothing", 1));
	}

	@GameTest
	public void aStructureIsLootedEvenIfItsContainerHasNoRoomForATrailMap(GameTestHelper helper) {
		assertLootingSetsAside(helper, () -> ContainerGameTests.unpackedTimes(helper, Blocks.BARREL, "trail_map-gametest:full_of_swords", 1));
	}

	/** Its chests lie below its only piece. */
	@GameTest
	public void aDesertPyramidIsLootedOnceOneOfItsChestsIsOpened(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		ChunkCoord pyramid = player.chunkEast(40);
		TestStructures.inStructure(helper, BuiltinStructures.DESERT_PYRAMID, new ChunkPos(pyramid.x(), pyramid.z()), List.of(ContainerGameTests.POS.above(11)),
				() -> openChest(helper));
		use(player, Map.of("minecraft:desert_pyramid", pyramid, IGLOO, player.chunkEast(60))).finishLoading();

		helper.runAfterDelay(SEARCH_TICKS, () -> {
			assertLeadsTo(helper, player.getMainHandItem(), IGLOO_NAME, player.chunkEast(60));
			helper.succeed();
		});
	}

	private static void assertLootingSetsAside(GameTestHelper helper, Supplier<?> looting) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		inVillage(helper, player.chunkEast(40), looting);
		use(player, Map.of(VILLAGE, player.chunkEast(40), IGLOO, player.chunkEast(60))).finishLoading();

		helper.runAfterDelay(SEARCH_TICKS, () -> {
			assertLeadsTo(helper, player.getMainHandItem(), IGLOO_NAME, player.chunkEast(60));
			helper.succeed();
		});
	}

	@GameTest
	public void everyStructureThatOverlapsAtTheContainerIsLooted(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		inVillage(helper, player.chunkEast(40), () ->
				inStructure(helper, BuiltinStructures.DESERT_PYRAMID, player.chunkEast(41), () -> openChest(helper)));
		use(player, Map.of(VILLAGE, player.chunkEast(40), "minecraft:desert_pyramid", player.chunkEast(41), IGLOO, player.chunkEast(60))).finishLoading();

		helper.runAfterDelay(SEARCH_TICKS, () -> {
			assertLeadsTo(helper, player.getMainHandItem(), IGLOO_NAME, player.chunkEast(60));
			helper.succeed();
		});
	}

	@GameTest
	public void aStructureLootedDuringTheSearchIsNotTheDestination(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		FakeStructures structures = use(player, Map.of(VILLAGE, player.chunkEast(40), IGLOO, player.chunkEast(60)));

		helper.startSequence()
			.thenIdle(SEARCH_TICKS)
			.thenExecute(() -> {
				inVillage(helper, player.chunkEast(40), () -> openChest(helper));
				structures.finishLoading();
			})
			.thenIdle(SEARCH_TICKS)
			.thenExecute(() -> assertLeadsTo(helper, player.getMainHandItem(), IGLOO_NAME, player.chunkEast(60)))
			.thenSucceed();
	}

	/** Reads the files of the world again, as a server that restarts does, then opens a map. */
	@GameTest
	public void lootedAndTargetedStructuresSurviveARestart(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		TestPlayer first = TestPlayer.holdingTrailMap(helper);
		TestPlayer second = TestPlayer.holdingTrailMap(helper, first.position());
		inVillage(helper, first.chunkEast(40), () -> openChest(helper));
		use(first, Map.of(VILLAGE, first.chunkEast(40), IGLOO, first.chunkEast(50))).finishLoading();

		helper.startSequence()
			.thenIdle(SEARCH_TICKS)
			.thenExecute(() -> {
				assertLeadsTo(helper, first.getMainHandItem(), IGLOO_NAME, first.chunkEast(50));
				StructureMemory before = StructureMemory.of(server);
				helper.assertTrue(server.saveEverything(true, true, true), "the world was not saved");
				SavedDataStorage restarted = new SavedDataStorage(server.getWorldPath(LevelResource.DATA), server.getFixerUpper(), server.registryAccess());
				StructureMemory read = restarted.get(StructureMemory.TYPE);
				helper.assertTrue(read != null && read != before, "no memory in the save");
				server.getDataStorage().set(StructureMemory.TYPE, read);
				use(second, Map.of(VILLAGE, first.chunkEast(40), IGLOO, first.chunkEast(50), "minecraft:mansion", first.chunkEast(60))).finishLoading();
			})
			.thenIdle(SEARCH_TICKS)
			.thenExecute(() -> assertLeadsTo(helper, second.getMainHandItem(), "structure.minecraft.mansion", first.chunkEast(60)))
			.thenSucceed();
	}

	/** One player's map leads to one structure, and the other's to the other. */
	private static void assertLeadToBoth(GameTestHelper helper, TestPlayer one, TestPlayer other, String nameA, ChunkCoord a, String nameB, ChunkCoord b) {
		boolean oneToA = isTranslation(one.getMainHandItem().getItemName(), nameA);
		assertLeadsTo(helper, (oneToA ? one : other).getMainHandItem(), nameA, a);
		assertLeadsTo(helper, (oneToA ? other : one).getMainHandItem(), nameB, b);
	}

	private static int openChest(GameTestHelper helper) {
		return ContainerGameTests.unpackedTimes(helper, Blocks.CHEST, "trail_map-gametest:one_stone", 1);
	}

	private static void inVillage(GameTestHelper helper, ChunkCoord startChunk, Supplier<?> action) {
		inStructure(helper, BuiltinStructures.VILLAGE_PLAINS, startChunk, action);
	}

	/** Runs {@code action} while the test's container is in a piece of a structure that starts in the given chunk. */
	private static Object inStructure(GameTestHelper helper, ResourceKey<Structure> structure, ChunkCoord startChunk, Supplier<?> action) {
		return TestStructures.inStructure(helper, structure, new ChunkPos(startChunk.x(), startChunk.z()), List.of(ContainerGameTests.POS), action::get);
	}

}
