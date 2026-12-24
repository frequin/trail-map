package io.github.frequin.trailmap.gametest;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundMapItemDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.MapDecorations;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.SavedDataStorage;

import io.github.frequin.trailmap.TrailMap;
import io.github.frequin.trailmap.domain.BlockXZ;
import io.github.frequin.trailmap.domain.ChunkCoord;
import io.github.frequin.trailmap.item.ModItems;
import io.github.frequin.trailmap.map.TrailMapOpening;
import io.github.frequin.trailmap.memory.StructureMemory;
import io.github.frequin.trailmap.settings.TrailMapSettings;

/** Opening a Trail Map: the search, then the filled map, or a message and the map kept. */
public class OpeningGameTests {

	private static final String VILLAGE = "minecraft:village_plains";
	private static final String VILLAGE_NAME = "structure.minecraft.village_plains";
	private static final String SEARCHING = "trail_map.opening.searching";
	static final String NOTHING_FOUND = "trail_map.opening.nothing_found";
	private static final String WRONG_DIMENSION = "trail_map.opening.wrong_dimension";
	static final String INTERRUPTED = "trail_map.opening.interrupted";

	private static final TagKey<Structure> EXCLUDED = TagKey.create(Registries.STRUCTURE, Identifier.parse("trail_map:excluded_destinations"));

	/** Enough ticks for a search over fake structures to end. */
	static final int SEARCH_TICKS = 5;

	@GameTest
	public void theMapBecomesAFilledMapWithTheNameAndAMarkerOnTheStructure(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		ChunkCoord village = player.chunkEast(40);
		FakeStructures structures = use(player, Map.of(VILLAGE, village));
		structures.finishLoading();

		helper.runAfterDelay(SEARCH_TICKS, () -> {
			ItemStack map = player.getMainHandItem();
			assertLeadsTo(helper, map, VILLAGE_NAME, village);
			helper.assertTrue(player.count(Items.FILLED_MAP) == 1 && player.count(ModItems.TRAIL_MAP) == 0, "one map should give one map");
			MapItemSavedData data = MapItem.getSavedData(map, helper.getLevel());
			helper.assertTrue(data != null, "the opened map has no map data");
			assertCentredOn(helper, data, village.minBlock());
			helper.succeed();
		});
	}

	@GameTest
	public void theClientReceivesTheMarkerInTheMiddleOfTheMap(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		use(player, Map.of(VILLAGE, player.chunkEast(40))).finishLoading();

		helper.runAfterDelay(SEARCH_TICKS, () -> {
			ItemStack map = player.getMainHandItem();
			MapItemSavedData data = MapItem.getSavedData(map, helper.getLevel());
			data.tickCarriedBy(player, map, null);
			helper.assertTrue(data.getUpdatePacket(map.get(DataComponents.MAP_ID), player) instanceof ClientboundMapItemDataPacket packet
					&& packet.decorations().orElseThrow().stream().anyMatch(marker -> marker.type().equals(MapDecorationTypes.RED_X) && marker.x() == 0 && marker.y() == 0),
					"no marker in the middle: " + data.getDecorations());
			helper.succeed();
		});
	}

	@GameTest
	public void theOpenedMapStaysCentredOnTheStructureAfterARestart(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		ChunkCoord village = player.chunkEast(40);
		use(player, Map.of(VILLAGE, village)).finishLoading();

		helper.runAfterDelay(SEARCH_TICKS, () -> {
			MinecraftServer server = helper.getLevel().getServer();
			MapId id = player.getMainHandItem().get(DataComponents.MAP_ID);
			helper.assertTrue(server.saveEverything(true, true, true), "the world was not saved");
			SavedDataStorage restarted = new SavedDataStorage(server.getWorldPath(LevelResource.DATA), server.getFixerUpper(), server.registryAccess());
			MapItemSavedData read = restarted.get(MapItemSavedData.type(id));
			helper.assertTrue(read != null && read != MapItem.getSavedData(id, helper.getLevel()), "no map in the save");
			assertCentredOn(helper, read, village.minBlock());
			helper.succeed();
		});
	}

	@GameTest
	public void theDestinationIsOneOfTheThreeNearestTypes(GameTestHelper helper) {
		List<TestPlayer> players = openings(helper);
		helper.runAfterDelay(SEARCH_TICKS, () -> {
			assertDestinations(helper, players, 1, 40, 80);
			helper.succeed();
		});
	}

	/** Its own environment: a reload changes the settings for every test running at the same time. */
	@GameTest(environment = "trail_map-gametest:reload_search_settings", maxTicks = 1200)
	public void aDatapackSetsTheRadiusAndTheNumberOfCandidateTypes(GameTestHelper helper) {
		Path pack = SettingsGameTests.pack(helper, "trail_map_test_search");
		List<TestPlayer> players = new ArrayList<>();
		helper.startSequence()
			.thenExecute(() -> {
				SettingsGameTests.writeSettings(pack, "{ \"candidate_types\": 2 }");
				SettingsGameTests.reload(helper);
			})
			.thenWaitUntil(() -> SettingsGameTests.assertSettings(helper, new TrailMapSettings(0.1, 2500, 2)))
			.thenExecute(() -> players.addAll(openings(helper)))
			.thenIdle(SEARCH_TICKS)
			.thenExecute(() -> {
				assertDestinations(helper, players, 1, 40);
				players.clear();
				SettingsGameTests.writeSettings(pack, "{ \"search_radius\": 500 }");
				SettingsGameTests.reload(helper);
			})
			.thenWaitUntil(() -> SettingsGameTests.assertSettings(helper, new TrailMapSettings(0.1, 500, 3)))
			.thenExecute(() -> players.addAll(openings(helper)))
			.thenIdle(SEARCH_TICKS)
			.thenExecute(() -> {
				assertDestinations(helper, players, 1);
				SettingsGameTests.delete(pack);
				SettingsGameTests.reload(helper);
			})
			.thenWaitUntil(() -> SettingsGameTests.assertSettings(helper, new TrailMapSettings(0.1, 2500, 3)))
			.thenSucceed();
	}

	@GameTest
	public void usingTheMapAgainDuringTheSearchNeitherConsumesNorDuplicatesIt(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		FakeStructures structures = use(player, Map.of(VILLAGE, player.chunkEast(40)));

		helper.startSequence()
			.thenIdle(SEARCH_TICKS)
			.thenExecute(() -> {
				assertKept(helper, player, SEARCHING);
				// Another search would find an igloo.
				use(player, Map.of("minecraft:igloo", player.chunkEast(1))).finishLoading();
			})
			.thenIdle(SEARCH_TICKS)
			.thenExecute(() -> {
				assertKept(helper, player, SEARCHING);
				structures.finishLoading();
			})
			.thenIdle(SEARCH_TICKS)
			.thenExecute(() -> {
				assertLeadsTo(helper, player.getMainHandItem(), VILLAGE_NAME, player.chunkEast(40));
				helper.assertTrue(player.count(Items.FILLED_MAP) == 1 && player.count(ModItems.TRAIL_MAP) == 0, "one map should give one map");
			})
			.thenSucceed();
	}

	@GameTest
	public void usingAnotherMapDuringTheSearchOpensOnlyThatOne(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		use(player, Map.of(VILLAGE, player.chunkEast(40)));
		player.getInventory().setItem(20, player.getMainHandItem());
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TRAIL_MAP));
		use(player, Map.of("minecraft:igloo", player.chunkEast(1))).finishLoading();

		helper.runAfterDelay(SEARCH_TICKS, () -> {
			assertLeadsTo(helper, player.getMainHandItem(), "structure.minecraft.igloo", player.chunkEast(1));
			assertUntouched(helper, player.getInventory().getItem(20));
			helper.assertTrue(player.count(Items.FILLED_MAP) == 1 && player.count(ModItems.TRAIL_MAP) == 1, "one of the two maps should be opened");
			helper.succeed();
		});
	}

	@GameTest
	public void withoutAStructureTheMapIsKeptAndAMessageSaysSo(GameTestHelper helper) {
		// The real world port: the gametest world generates no structures.
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		player.useHeldItem();
		helper.runAfterDelay(SEARCH_TICKS, () -> {
			assertKept(helper, player, NOTHING_FOUND);
			helper.succeed();
		});
	}

	@GameTest
	public void aStructureFartherThan2500BlocksIsNotFound(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		use(player, Map.of(VILLAGE, player.chunkEast(158))).finishLoading();
		helper.runAfterDelay(SEARCH_TICKS, () -> {
			assertKept(helper, player, NOTHING_FOUND);
			helper.succeed();
		});
	}

	@GameTest(dimension = "minecraft:the_nether")
	public void outsideTheOverworldTheMapIsKeptAndAMessageSaysSo(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		use(player, Map.of(VILLAGE, player.chunkEast(1))).finishLoading();
		helper.runAfterDelay(SEARCH_TICKS, () -> {
			assertKept(helper, player, WRONG_DIMENSION);
			helper.succeed();
		});
	}

	@GameTest
	public void anExcludedStructureIsNeverADestination(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		use(player, Map.of("minecraft:stronghold", player.chunkEast(2), VILLAGE, player.chunkEast(40))).finishLoading();
		helper.runAfterDelay(SEARCH_TICKS, () -> {
			assertLeadsTo(helper, player.getMainHandItem(), VILLAGE_NAME, player.chunkEast(40));
			helper.succeed();
		});
	}

	@GameTest
	public void theDefaultExclusionsAreThoseOfTheSpec(GameTestHelper helper) {
		Set<String> excluded = structures(helper).getOrThrow(EXCLUDED).stream()
				.map(holder -> holder.unwrapKey().orElseThrow().identifier().toString())
				.collect(Collectors.toCollection(TreeSet::new));
		Set<String> expected = new TreeSet<>(Set.of("minecraft:stronghold", "minecraft:buried_treasure", "minecraft:monument", "minecraft:swamp_hut",
				"minecraft:trail_ruins", "minecraft:ruined_portal", "minecraft:ruined_portal_desert", "minecraft:ruined_portal_jungle",
				"minecraft:ruined_portal_mountain", "minecraft:ruined_portal_nether", "minecraft:ruined_portal_ocean", "minecraft:ruined_portal_swamp"));
		helper.assertTrue(excluded.equals(expected), "excluded: " + excluded);
		helper.succeed();
	}

	@GameTest
	public void aStructureOfAnotherModWithoutTranslationGetsAReadableName(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		use(player, Map.of("trail_map-gametest:old_ruins/sunken-library_2", player.chunkEast(3))).finishLoading();
		helper.runAfterDelay(SEARCH_TICKS, () -> {
			Component name = player.getMainHandItem().get(DataComponents.ITEM_NAME);
			// No language has the key: the text shown is the fallback.
			helper.assertTrue(name != null && name.getString().equals("Old Ruins Sunken Library 2"), "map name " + name);
			helper.succeed();
		});
	}

	@GameTest
	public void everyVanillaDestinationHasANameInBothLanguages(GameTestHelper helper) throws Exception {
		for (String language : List.of("en_us", "fr_fr")) {
			JsonObject lang;
			try (InputStream in = TrailMap.class.getResourceAsStream("/assets/trail_map/lang/" + language + ".json")) {
				lang = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			}
			List<String> missing = structures(helper).listElements()
					.filter(structure -> structure.key().identifier().getNamespace().equals("minecraft") && !structure.is(EXCLUDED))
					.filter(structure -> structure.value().biomes().stream().anyMatch(biome -> biome.is(BiomeTags.IS_OVERWORLD)))
					.map(structure -> "structure.minecraft." + structure.key().identifier().getPath())
					.filter(key -> !lang.has(key))
					.toList();
			helper.assertTrue(missing.isEmpty(), language + " lacks " + missing);
		}
		helper.succeed();
	}

	@GameTest
	public void aMapPutAwayDuringTheSearchStaysIntact(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		FakeStructures structures = use(player, Map.of(VILLAGE, player.chunkEast(40)));
		player.getInventory().setItem(20, player.getMainHandItem());
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
		structures.finishLoading();

		helper.runAfterDelay(SEARCH_TICKS, () -> {
			assertUntouched(helper, player.getInventory().getItem(20));
			assertNotOpened(helper, player, INTERRUPTED);
			helper.assertTrue(player.getMainHandItem().is(Items.STICK), "hand holds " + player.getMainHandItem());
			helper.succeed();
		});
	}

	@GameTest
	public void anotherMapInTheHandAtTheEndIsNotOpenedInstead(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		FakeStructures structures = use(player, Map.of(VILLAGE, player.chunkEast(40)));
		player.getInventory().setItem(20, player.getMainHandItem());
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TRAIL_MAP));
		structures.finishLoading();

		helper.runAfterDelay(SEARCH_TICKS, () -> {
			assertUntouched(helper, player.getMainHandItem());
			assertUntouched(helper, player.getInventory().getItem(20));
			assertNotOpened(helper, player, INTERRUPTED);
			helper.succeed();
		});
	}

	@GameTest
	public void aMapDroppedDuringTheSearchStaysIntact(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		FakeStructures structures = use(player, Map.of(VILLAGE, player.chunkEast(40)));
		ItemEntity dropped = player.drop(player.getInventory().removeFromSelected(true), true, Prediction.SERVER_ONLY);
		structures.finishLoading();

		helper.runAfterDelay(SEARCH_TICKS, () -> {
			assertUntouched(helper, dropped.getItem());
			assertNotOpened(helper, player, INTERRUPTED);
			helper.assertTrue(player.getMainHandItem().isEmpty(), "hand holds " + player.getMainHandItem());
			dropped.discard();
			helper.succeed();
		});
	}

	@GameTest
	public void aMapMovedToTheOtherHandIsStillHeld(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		FakeStructures structures = use(player, Map.of(VILLAGE, player.chunkEast(40)));
		player.setItemInHand(InteractionHand.OFF_HAND, player.getMainHandItem());
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		structures.finishLoading();

		helper.runAfterDelay(SEARCH_TICKS, () -> {
			assertLeadsTo(helper, player.getOffhandItem(), VILLAGE_NAME, player.chunkEast(40));
			helper.assertTrue(player.getMainHandItem().isEmpty(), "main hand holds " + player.getMainHandItem());
			helper.succeed();
		});
	}

	@GameTest
	public void aPlayerWhoDiesDuringTheSearchKeepsTheMapIntact(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		FakeStructures structures = use(player, Map.of(VILLAGE, player.chunkEast(40)));
		// As with the keepInventory rule: the map is still in the hand.
		player.setHealth(0);
		structures.finishLoading();

		helper.runAfterDelay(SEARCH_TICKS, () -> {
			assertUntouched(helper, player.getMainHandItem());
			helper.assertTrue(player.count(Items.FILLED_MAP) == 0, "the map was opened");
			helper.succeed();
		});
	}

	@GameTest
	public void aPlayerWhoLeavesTheOverworldDuringTheSearchKeepsTheMapIntact(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		FakeStructures structures = use(player, Map.of(VILLAGE, player.chunkEast(40)));
		player.setServerLevel(helper.getLevel().getServer().getLevel(Level.NETHER));
		structures.finishLoading();

		helper.runAfterDelay(SEARCH_TICKS, () -> {
			assertKept(helper, player, WRONG_DIMENSION);
			helper.succeed();
		});
	}

	@GameTest
	@SuppressWarnings("removal")
	public void aPlayerWhoDisconnectsDuringTheSearchKeepsTheMapIntact(GameTestHelper helper) {
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		ItemStack map = new ItemStack(ModItems.TRAIL_MAP);
		player.setItemInHand(InteractionHand.MAIN_HAND, map);
		ChunkCoord near = ChunkCoord.containing(new BlockXZ(player.getBlockX(), player.getBlockZ()));
		FakeStructures structures = new FakeStructures(Map.of(VILLAGE, near));
		TrailMapOpening.withWorld(level -> structures, () -> player.gameMode.useItem(player, player.level(), map, InteractionHand.MAIN_HAND));
		helper.assertTrue(TrailMapOpening.isSearching(player), "no search started");

		player.connection.onDisconnect(new DisconnectionDetails(Component.literal("test")));

		helper.assertFalse(TrailMapOpening.isSearching(player), "the search goes on after the player left");
		structures.finishLoading();
		helper.runAfterDelay(SEARCH_TICKS, () -> {
			assertUntouched(helper, player.getMainHandItem());
			helper.succeed();
		});
	}

	@GameTest
	public void theCartographyTableAndTheRecipeCopyTheOpenedMap(GameTestHelper helper) {
		TestPlayer player = TestPlayer.holdingTrailMap(helper);
		use(player, Map.of(VILLAGE, player.chunkEast(40))).finishLoading();

		helper.runAfterDelay(SEARCH_TICKS, () -> {
			ItemStack opened = player.getMainHandItem();
			Tag memory = StructureMemory.TYPE.codec().encodeStart(NbtOps.INSTANCE, StructureMemory.of(helper.getLevel().getServer())).getOrThrow();
			CartographyTableMenu menu = new CartographyTableMenu(0, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(BlockPos.ZERO)));
			menu.getSlot(0).set(opened.copy());
			menu.getSlot(1).set(new ItemStack(Items.MAP));
			assertCopy(helper, opened, menu.getSlot(2).getItem());

			CraftingInput input = CraftingInput.of(2, 1, List.of(opened.copy(), new ItemStack(Items.MAP)));
			Optional<RecipeHolder<CraftingRecipe>> recipe = helper.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel());
			helper.assertTrue(recipe.isPresent(), "no cloning recipe for an opened map");
			assertCopy(helper, opened, recipe.get().value().assemble(input));
			helper.assertTrue(StructureMemory.TYPE.codec().encodeStart(NbtOps.INSTANCE, StructureMemory.of(helper.getLevel().getServer())).getOrThrow().equals(memory),
					"copying the map changed the looted or targeted structures");
			helper.succeed();
		});
	}

	/** Uses the map in hand; the search it starts sees the given structures, and lasts until they finish loading. */
	static FakeStructures use(TestPlayer player, Map<String, ChunkCoord> startChunks) {
		FakeStructures structures = new FakeStructures(startChunks);
		TrailMapOpening.withWorld(level -> structures, player::useHeldItem);
		return structures;
	}

	/** Enough players for every Candidate Type to be drawn: one of three is missed about once in 10^10 runs. */
	private static List<TestPlayer> openings(GameTestHelper helper) {
		List<TestPlayer> players = new ArrayList<>();
		for (int i = 0; i < 60; i++) {
			TestPlayer player = TestPlayer.holdingTrailMap(helper);
			use(player, Map.of("minecraft:igloo", player.chunkEast(1), VILLAGE, player.chunkEast(40), "minecraft:mansion", player.chunkEast(80),
					"minecraft:pillager_outpost", player.chunkEast(120))).finishLoading();
			players.add(player);
		}
		return players;
	}

	/** The players' maps lead to all the structures this many chunks east, and to no other. */
	private static void assertDestinations(GameTestHelper helper, List<TestPlayer> players, int... chunksEast) {
		Set<Integer> expected = Arrays.stream(chunksEast).map(chunks -> players.getFirst().chunkEast(chunks).minBlock().x()).boxed().collect(Collectors.toSet());
		Set<Integer> drawn = players.stream()
				.map(player -> player.getMainHandItem().getOrDefault(DataComponents.MAP_DECORATIONS, MapDecorations.EMPTY))
				.flatMap(markers -> markers.decorations().values().stream())
				.map(marker -> (int) marker.x())
				.collect(Collectors.toSet());
		helper.assertTrue(drawn.equals(expected), "markers at x " + drawn + ", expected " + expected);
	}

	private static Registry<Structure> structures(GameTestHelper helper) {
		return helper.getLevel().registryAccess().lookupOrThrow(Registries.STRUCTURE);
	}

	static void assertLeadsTo(GameTestHelper helper, ItemStack map, String nameKey, ChunkCoord chunk) {
		helper.assertTrue(map.is(Items.FILLED_MAP) && map.getCount() == 1, "expected a filled map, got " + map);
		helper.assertTrue(isTranslation(map.get(DataComponents.ITEM_NAME), nameKey), "map name " + map.get(DataComponents.ITEM_NAME));
		MapDecorations decorations = map.get(DataComponents.MAP_DECORATIONS);
		helper.assertTrue(decorations != null && decorations.decorations().size() == 1, "decorations " + decorations);
		MapDecorations.Entry marker = decorations.decorations().values().iterator().next();
		BlockXZ pos = chunk.minBlock();
		helper.assertTrue(marker.x() == pos.x() && marker.z() == pos.z(), "marker at " + marker.x() + ", " + marker.z() + ", structure at " + pos);
	}

	private static void assertCentredOn(GameTestHelper helper, MapItemSavedData data, BlockXZ pos) {
		helper.assertTrue(data.centerX == pos.x() && data.centerZ == pos.z(), "map centred on " + data.centerX + ", " + data.centerZ + ", structure at " + pos);
	}

	/** The map is still in the hand, not opened, and the last message is the given one. */
	static void assertKept(GameTestHelper helper, TestPlayer player, String message) {
		assertUntouched(helper, player.getMainHandItem());
		assertNotOpened(helper, player, message);
		helper.assertTrue(player.count(ModItems.TRAIL_MAP) == 1, "the player has " + player.count(ModItems.TRAIL_MAP) + " Trail Maps");
	}

	private static void assertNotOpened(GameTestHelper helper, TestPlayer player, String message) {
		helper.assertTrue(player.count(Items.FILLED_MAP) == 0, "a map was opened");
		helper.assertTrue(!player.overlayMessages.isEmpty() && isTranslation(player.overlayMessages.getLast(), message),
				"expected " + message + ", got " + player.overlayMessages);
	}

	private static void assertUntouched(GameTestHelper helper, ItemStack stack) {
		helper.assertTrue(stack.is(ModItems.TRAIL_MAP) && stack.getCount() == 1 && stack.getComponentsPatch().isEmpty(), "expected an unopened map, got " + stack);
	}

	private static void assertCopy(GameTestHelper helper, ItemStack original, ItemStack copy) {
		helper.assertTrue(copy.is(Items.FILLED_MAP) && copy.getCount() == 2, "copy " + copy);
		helper.assertTrue(ItemStack.isSameItemSameComponents(original, copy), "copy " + copy.getComponentsPatch() + " of " + original.getComponentsPatch());
	}

	static boolean isTranslation(Component component, String key) {
		return component != null && component.getContents() instanceof TranslatableContents t && t.getKey().equals(key);
	}

}
