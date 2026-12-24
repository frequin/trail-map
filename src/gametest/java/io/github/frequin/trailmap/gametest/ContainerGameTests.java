package io.github.frequin.trailmap.gametest;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.loot.LootTable;

import io.github.frequin.trailmap.container.ContainerLoot;
import io.github.frequin.trailmap.item.ModItems;
import io.github.frequin.trailmap.settings.TrailMapSettings;

/** Trail Maps in structure containers: chance, placement, containers and places concerned. */
public class ContainerGameTests {

	private static final String MINESHAFT_LOOT = "minecraft:chests/abandoned_mineshaft";
	private static final String ONE_STONE = "trail_map-gametest:one_stone";
	static final BlockPos POS = new BlockPos(1, 1, 1);

	/** All the draws are in the same structure: maps already found there do not lower the chance. */
	@GameTest
	public void aboutOneInTenChestsOfTheSameStructureGetsATrailMap(GameTestHelper helper) {
		int maps = inMineshaft(helper, () -> unpackedTimes(helper, Blocks.CHEST, MINESHAFT_LOOT, 2000));

		helper.assertTrue(maps > 140 && maps < 260, "Trail Maps in 2000 chests of one structure: " + maps);
		helper.succeed();
	}

	@GameTest
	public void containersOutsideAnyStructureNeverGetATrailMap(GameTestHelper helper) {
		assertNoMap(helper, "chests outside any structure", unpackedTimes(helper, Blocks.CHEST, MINESHAFT_LOOT, 200));
		helper.succeed();
	}

	@GameTest
	public void aContainerBetweenTwoPiecesOfAStructureNeverGetsATrailMap(GameTestHelper helper) {
		int maps = TestStructures.inStructure(helper, BuiltinStructures.MINESHAFT, List.of(POS.west(), POS.east()),
				() -> unpackedTimes(helper, Blocks.CHEST, MINESHAFT_LOOT, 200));

		assertNoMap(helper, "chests between two pieces", maps);
		helper.succeed();
	}

	/** The chests of a desert pyramid lie 11 blocks below its only piece. */
	@GameTest
	public void aContainerUnderAStructureTaggedAtAnyHeightCanGetATrailMap(GameTestHelper helper) {
		int maps = TestStructures.inStructure(helper, BuiltinStructures.DESERT_PYRAMID, List.of(POS.above(11)),
				() -> unpackedTimes(helper, Blocks.CHEST, ONE_STONE, 400));

		assertAboutOneInTenOf400(helper, "chests under a desert pyramid", maps);
		helper.succeed();
	}

	/** A reloaded igloo is known at another height than its own, above or below it. */
	@GameTest
	public void aContainerAboveAStructureTaggedAtAnyHeightCanGetATrailMap(GameTestHelper helper) {
		int maps = TestStructures.inStructure(helper, BuiltinStructures.IGLOO, List.of(POS.below(20)),
				() -> unpackedTimes(helper, Blocks.CHEST, ONE_STONE, 400));

		assertAboutOneInTenOf400(helper, "chests above an igloo's piece", maps);
		helper.succeed();
	}

	@GameTest
	public void aContainerBesideAStructureTaggedAtAnyHeightNeverGetsATrailMap(GameTestHelper helper) {
		int maps = TestStructures.inStructure(helper, BuiltinStructures.DESERT_PYRAMID, List.of(POS.above(11).west(), POS.above(11).east()),
				() -> unpackedTimes(helper, Blocks.CHEST, ONE_STONE, 200));

		assertNoMap(helper, "chests beside a desert pyramid", maps);
		helper.succeed();
	}

	/** Such as the chest of a dungeon. */
	@GameTest
	public void aContainerUnderAnotherStructureNeverGetsATrailMap(GameTestHelper helper) {
		int maps = TestStructures.inStructure(helper, BuiltinStructures.VILLAGE_PLAINS, List.of(POS.above()),
				() -> unpackedTimes(helper, Blocks.CHEST, ONE_STONE, 200));

		assertNoMap(helper, "chests under a village", maps);
		helper.succeed();
	}

	@GameTest
	public void theStructuresTaggedAtAnyHeightAreThoseWhosePiecesDoNotCoverTheirChests(GameTestHelper helper) {
		Set<String> tagged = helper.getLevel().registryAccess().lookupOrThrow(Registries.STRUCTURE)
				.getOrThrow(TagKey.create(Registries.STRUCTURE, Identifier.parse("trail_map:containers_at_any_height"))).stream()
				.map(holder -> holder.unwrapKey().orElseThrow().identifier().toString())
				.collect(Collectors.toCollection(TreeSet::new));

		helper.assertTrue(tagged.equals(Set.of("minecraft:desert_pyramid", "minecraft:jungle_pyramid", "minecraft:igloo", "minecraft:ocean_ruin_cold",
				"minecraft:ocean_ruin_warm")), "tagged " + tagged);
		helper.succeed();
	}

	@GameTest
	public void chestsTrappedChestsAndBarrelsCanGetATrailMap(GameTestHelper helper) {
		for (Block block : List.<Block>of(Blocks.CHEST, Blocks.TRAPPED_CHEST, Blocks.BARREL)) {
			int maps = inMineshaft(helper, () -> unpackedTimes(helper, block, MINESHAFT_LOOT, 400));
			assertAboutOneInTenOf400(helper, block.toString(), maps);
		}
		helper.succeed();
	}

	@GameTest
	public void unlistedContainersNeverGetATrailMap(GameTestHelper helper) {
		for (Block block : List.<Block>of(Blocks.DECORATED_POT, Blocks.DISPENSER, Blocks.DROPPER, Blocks.HOPPER, Blocks.COPPER_CHEST.asList().getFirst())) {
			assertNoMap(helper, block.toString(), inMineshaft(helper, () -> unpackedTimes(helper, block, ONE_STONE, 200)));
		}
		helper.succeed();
	}

	@GameTest
	public void aContainerWhoseLootTableGivesNothingNeverGetsATrailMap(GameTestHelper helper) {
		assertNoMap(helper, "chests without loot", inMineshaft(helper, () -> unpackedTimes(helper, Blocks.CHEST, "trail_map-gametest:nothing", 200)));
		helper.succeed();
	}

	@GameTest
	public void theContainerTagsHoldTheirDefaults(GameTestHelper helper) {
		List<Block> blocks = new ArrayList<>();
		BuiltInRegistries.BLOCK.getTagOrEmpty(ContainerLoot.CONTAINERS).forEach(holder -> blocks.add(holder.value()));
		helper.assertTrue(blocks.equals(List.of(Blocks.CHEST, Blocks.TRAPPED_CHEST, Blocks.BARREL)), "containers " + blocks);
		List<EntityType<?>> entities = new ArrayList<>();
		BuiltInRegistries.ENTITY_TYPE.getTagOrEmpty(ContainerLoot.CONTAINER_ENTITIES).forEach(holder -> entities.add(holder.value()));
		helper.assertTrue(entities.equals(List.of(EntityTypes.CHEST_MINECART)), "container entities " + entities);
		helper.succeed();
	}

	@GameTest
	public void aFullContainerRegroupsTwoStacksToMakeRoomWithoutLosingAnything(GameTestHelper helper) {
		int maps = inMineshaft(helper, () -> unpackedTimes(helper, Blocks.CHEST, "trail_map-gametest:full_of_stone", 400,
				chest -> helper.assertTrue(count(chest, Items.STONE) == 27, "stone " + count(chest, Items.STONE))));

		assertAboutOneInTenOf400(helper, "chests full of stone", maps);
		helper.succeed();
	}

	@GameTest
	public void aFullContainerWithNothingToRegroupKeepsItsContentsAndGetsNoTrailMap(GameTestHelper helper) {
		int maps = inMineshaft(helper, () -> unpackedTimes(helper, Blocks.CHEST, "trail_map-gametest:full_of_swords", 400,
				chest -> helper.assertTrue(count(chest, Items.IRON_SWORD) == 27, "swords " + count(chest, Items.IRON_SWORD))));

		assertNoMap(helper, "chests full of swords", maps);
		helper.succeed();
	}

	@GameTest
	public void chestMinecartsCanGetATrailMap(GameTestHelper helper) {
		int maps = inMineshaft(helper, () -> vehicleUnpackedTimes(helper, EntityTypes.CHEST_MINECART, 400));

		assertAboutOneInTenOf400(helper, "chest minecarts", maps);
		helper.succeed();
	}

	@GameTest
	public void unlistedContainerEntitiesNeverGetATrailMap(GameTestHelper helper) {
		for (EntityType<?> type : List.<EntityType<?>>of(EntityTypes.HOPPER_MINECART, EntityTypes.DARK_OAK_CHEST_BOAT)) {
			assertNoMap(helper, type.toString(), inMineshaft(helper, () -> vehicleUnpackedTimes(helper, type, 200)));
		}
		helper.succeed();
	}

	@GameTest
	public void richStructuresAndStrongholdsHaveTheSameChance(GameTestHelper helper) {
		for (ResourceKey<Structure> structure : List.of(BuiltinStructures.STRONGHOLD, BuiltinStructures.ANCIENT_CITY, BuiltinStructures.WOODLAND_MANSION)) {
			assertAboutOneInTenOf400(helper, "chests of " + structure.identifier(),
					inStructure(helper, structure, () -> unpackedTimes(helper, Blocks.CHEST, ONE_STONE, 400)));
		}
		helper.succeed();
	}

	@GameTest(dimension = "minecraft:the_nether")
	public void netherContainersCanGetATrailMap(GameTestHelper helper) {
		assertAboutOneInTenOf400(helper, "Nether fortress chests",
				inStructure(helper, BuiltinStructures.FORTRESS, () -> unpackedTimes(helper, Blocks.CHEST, "minecraft:chests/nether_bridge", 400)));
		helper.succeed();
	}

	@GameTest(dimension = "minecraft:the_end")
	public void endContainersCanGetATrailMap(GameTestHelper helper) {
		assertAboutOneInTenOf400(helper, "End city chests",
				inStructure(helper, BuiltinStructures.END_CITY, () -> unpackedTimes(helper, Blocks.CHEST, "minecraft:chests/end_city_treasure", 400)));
		helper.succeed();
	}

	@GameTest
	public void aChestPlacedByAPlayerInAStructureNeverGetsATrailMap(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		int maps = inMineshaft(helper, () -> {
			int found = 0;
			for (int i = 0; i < 200; i++) {
				helper.setBlock(POS, Blocks.AIR);
				helper.setBlock(POS, Blocks.CHEST);
				ChestBlockEntity chest = helper.getBlockEntity(POS, ChestBlockEntity.class);
				chest.setItem(0, new ItemStack(Items.STONE));
				open(helper, player);
				found += maps(chest);
				chest.clearContent();
			}
			return found;
		});

		assertNoMap(helper, "chests placed by a player", maps);
		helper.succeed();
	}

	@GameTest
	public void aNeverOpenedChestSavedBeforeTheModCanGetATrailMapWhenOpened(GameTestHelper helper) {
		helper.setBlock(POS, Blocks.CHEST);
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		int maps = inMineshaft(helper, () -> {
			int found = 0;
			for (int i = 0; i < 400; i++) {
				CompoundTag saved = new CompoundTag();
				saved.putString("id", "minecraft:chest");
				saved.putString("LootTable", ONE_STONE);
				saved.putLong("LootTableSeed", helper.getLevel().getRandom().nextLong());
				helper.getLevel().setBlockEntity(BlockEntity.loadStatic(helper.absolutePos(POS), helper.getBlockState(POS), saved, helper.getLevel().registryAccess()));
				open(helper, player);
				found += maps(helper.getBlockEntity(POS, ChestBlockEntity.class));
			}
			return found;
		});

		assertAboutOneInTenOf400(helper, "old chests", maps);
		helper.succeed();
	}

	@GameTest
	public void aHopperUnderANeverOpenedChestCanFindATrailMap(GameTestHelper helper) {
		helper.setBlock(POS, Blocks.CHEST);
		helper.setBlock(POS.below(), Blocks.HOPPER);
		ChestBlockEntity chest = helper.getBlockEntity(POS, ChestBlockEntity.class);
		HopperBlockEntity hopper = helper.getBlockEntity(POS.below(), HopperBlockEntity.class);
		int maps = inMineshaft(helper, () -> {
			int found = 0;
			for (int i = 0; i < 400; i++) {
				chest.clearContent();
				hopper.clearContent();
				chest.setLootTable(lootTable(ONE_STONE), helper.getLevel().getRandom().nextLong());
				HopperBlockEntity.suckInItems(helper.getLevel(), hopper);
				found += maps(chest) + maps(hopper);
			}
			return found;
		});

		assertAboutOneInTenOf400(helper, "chests emptied by a hopper", maps);
		helper.succeed();
	}

	@GameTest
	public void aChestMinecartBrokenBeforeBeingOpenedCanDropATrailMap(GameTestHelper helper) {
		inMineshaft(helper, () -> {
			for (int i = 0; i < 400; i++) {
				MinecartChest minecart = helper.spawn(EntityTypes.CHEST_MINECART, POS);
				minecart.setLootTable(lootTable(ONE_STONE), helper.getLevel().getRandom().nextLong());
				minecart.hurtServer(helper.getLevel(), helper.getLevel().damageSources().generic(), 1000);
				helper.assertTrue(minecart.isRemoved(), "the minecart is not broken");
			}
			return null;
		});

		List<ItemEntity> drops = helper.getEntities(EntityTypes.ITEM);
		int maps = drops.stream().filter(drop -> drop.getItem().is(ModItems.TRAIL_MAP)).mapToInt(drop -> drop.getItem().getCount()).sum();
		drops.forEach(Entity::discard);
		assertAboutOneInTenOf400(helper, "broken chest minecarts", maps);
		helper.succeed();
	}

	/** Its own environment: a reload changes the chance for every test running at the same time. */
	@GameTest(environment = "trail_map-gametest:reload_chance", maxTicks = 1200)
	public void aDatapackSetsTheChance(GameTestHelper helper) {
		Path pack = SettingsGameTests.pack(helper, "trail_map_test_chance");
		helper.startSequence()
			.thenExecute(() -> {
				SettingsGameTests.writeSettings(pack, "{ \"chance\": 1 }");
				SettingsGameTests.reload(helper);
			})
			.thenWaitUntil(() -> SettingsGameTests.assertSettings(helper, new TrailMapSettings(1, 2500, 3)))
			.thenExecute(() -> {
				int maps = inMineshaft(helper, () -> unpackedTimes(helper, Blocks.CHEST, ONE_STONE, 100));
				helper.assertTrue(maps == 100, "Trail Maps in 100 chests with a chance of 1: " + maps);
				SettingsGameTests.writeSettings(pack, "{ \"chance\": 0 }");
				SettingsGameTests.reload(helper);
			})
			.thenWaitUntil(() -> SettingsGameTests.assertSettings(helper, new TrailMapSettings(0, 2500, 3)))
			.thenExecute(() -> {
				assertNoMap(helper, "chests with a chance of 0", inMineshaft(helper, () -> unpackedTimes(helper, Blocks.CHEST, ONE_STONE, 100)));
				SettingsGameTests.delete(pack);
				SettingsGameTests.reload(helper);
			})
			.thenWaitUntil(() -> SettingsGameTests.assertSettings(helper, new TrailMapSettings(0.1, 2500, 3)))
			.thenSucceed();
	}

	/** Opens the container at {@link #POS} as a right click does. */
	private static void open(GameTestHelper helper, ServerPlayer player) {
		MenuProvider menu = helper.getBlockState(POS).getMenuProvider(helper.getLevel(), helper.absolutePos(POS));
		helper.assertTrue(menu != null && menu.createMenu(0, player.getInventory(), player) != null, "the container does not open");
	}

	private static void assertNoMap(GameTestHelper helper, String what, int maps) {
		helper.assertTrue(maps == 0, "Trail Maps in " + what + ": " + maps);
	}

	private static void assertAboutOneInTenOf400(GameTestHelper helper, String what, int maps) {
		helper.assertTrue(maps > 12 && maps < 72, "Trail Maps in 400 " + what + ": " + maps);
	}

	private static <T> T inMineshaft(GameTestHelper helper, Supplier<T> action) {
		return inStructure(helper, BuiltinStructures.MINESHAFT, action);
	}

	/** Runs {@code action} while {@link #POS} is in a piece of {@code structure}. */
	private static <T> T inStructure(GameTestHelper helper, ResourceKey<Structure> structure, Supplier<T> action) {
		return TestStructures.inStructure(helper, structure, List.of(POS), action);
	}

	/** Places {@code block}, then {@code times} times: gives it {@code table}, unpacks it and counts its Trail Maps. */
	static int unpackedTimes(GameTestHelper helper, Block block, String table, int times) {
		return unpackedTimes(helper, block, table, times, container -> { });
	}

	/** Same, and runs {@code check} on the container after each unpacking. */
	private static int unpackedTimes(GameTestHelper helper, Block block, String table, int times, Consumer<Container> check) {
		helper.setBlock(POS, block);
		RandomizableContainer container = (RandomizableContainer) helper.getBlockEntity(POS, BlockEntity.class);
		int maps = 0;
		for (int i = 0; i < times; i++) {
			container.clearContent();
			container.setLootTable(lootTable(table), helper.getLevel().getRandom().nextLong());
			container.unpackLootTable(null);
			int found = maps(container);
			helper.assertTrue(found <= 1, found + " Trail Maps in one container");
			maps += found;
			check.accept(container);
		}
		return maps;
	}

	/** Spawns a container entity, then {@code times} times: gives it one stone as loot, unpacks it and counts its Trail Maps. */
	private static int vehicleUnpackedTimes(GameTestHelper helper, EntityType<?> type, int times) {
		ContainerEntity vehicle = (ContainerEntity) helper.spawn(type, POS);
		int maps = 0;
		for (int i = 0; i < times; i++) {
			vehicle.clearItemStacks();
			vehicle.setContainerLootTable(lootTable(ONE_STONE));
			vehicle.setContainerLootTableSeed(helper.getLevel().getRandom().nextLong());
			vehicle.unpackChestVehicleLootTable(null);
			maps += maps(vehicle);
		}
		((Entity) vehicle).discard();
		return maps;
	}

	private static ResourceKey<LootTable> lootTable(String table) {
		return ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse(table));
	}

	private static int maps(Container container) {
		return count(container, ModItems.TRAIL_MAP);
	}

	private static int count(Container container, Item item) {
		int count = 0;
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			if (container.getItem(slot).is(item)) {
				count += container.getItem(slot).getCount();
			}
		}
		return count;
	}
}
