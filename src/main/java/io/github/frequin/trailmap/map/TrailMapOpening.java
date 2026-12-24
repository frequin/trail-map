package io.github.frequin.trailmap.map;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;

import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import io.github.frequin.trailmap.Seam;
import io.github.frequin.trailmap.TrailMap;
import io.github.frequin.trailmap.domain.BlockXZ;
import io.github.frequin.trailmap.domain.Clock;
import io.github.frequin.trailmap.domain.search.NearestFirstSearch;
import io.github.frequin.trailmap.domain.search.SearchRequest;
import io.github.frequin.trailmap.domain.search.SearchResult;
import io.github.frequin.trailmap.domain.search.SearchScheduler;
import io.github.frequin.trailmap.domain.search.WorldPort;
import io.github.frequin.trailmap.item.ModItems;
import io.github.frequin.trailmap.memory.StructureMemory;
import io.github.frequin.trailmap.mixin.MapItemSavedDataInvoker;
import io.github.frequin.trailmap.search.MinecraftWorld;
import io.github.frequin.trailmap.settings.TrailMapSettings;

/**
 * Opening a Trail Map: using it in the Overworld starts a search from the player's position, spread over ticks. The map
 * itself does not change until the search ends; it then becomes a vanilla filled map leading to the Destination, if the
 * player still holds it.
 */
public final class TrailMapOpening {

	/** Structures that are never a Destination. */
	public static final TagKey<Structure> EXCLUDED_DESTINATIONS = TagKey.create(Registries.STRUCTURE, TrailMap.id("excluded_destinations"));

	private static final Component SEARCHING = Component.translatable("trail_map.opening.searching");
	private static final Component NOTHING_FOUND = Component.translatable("trail_map.opening.nothing_found");
	private static final Component WRONG_DIMENSION = Component.translatable("trail_map.opening.wrong_dimension");
	private static final Component INTERRUPTED = Component.translatable("trail_map.opening.interrupted");

	/** Zoom of the vanilla explorer maps. */
	private static final byte MAP_SCALE = 2;

	/**
	 * A map being opened.
	 *
	 * @param map the very stack the player used, compared by identity: another Trail Map is not the one being opened, and
	 *            neither is a copy, such as the map saved by a player who left
	 */
	private record Opening(ServerPlayer player, ItemStack map) {

		boolean isFor(ServerPlayer player, ItemStack map) {
			return this.player == player && this.map == map;
		}

		/** The hand that holds the map, or {@code null} if it left the player's hands. */
		@Nullable InteractionHand hand() {
			if (map.is(ModItems.TRAIL_MAP)) {
				for (InteractionHand hand : InteractionHand.values()) {
					if (player.getItemInHand(hand) == map) {
						return hand;
					}
				}
			}
			return null;
		}

	}

	private static final SearchScheduler<UUID> SEARCHES = new SearchScheduler<>(Clock.SYSTEM, SearchScheduler.DEFAULT_TICK_BUDGET_NANOS);
	/** The opening each running search is for. */
	private static final Map<UUID, Opening> OPENINGS = new HashMap<>();
	private static final Seam<Function<ServerLevel, WorldPort<?>>> WORLD = new Seam<>(MinecraftWorld::new);

	private TrailMapOpening() {
	}

	public static void init() {
		MinecraftWorld.init();
		ServerTickEvents.END_SERVER_TICK.register(server -> SEARCHES.tick());
		ServerPlayerEvents.LEAVE.register(player -> SEARCHES.cancel(player.getUUID()));
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> SEARCHES.cancelAll());
	}

	/** Searches started during {@code action} see the given world. Test seam: the gametest world has no structures. */
	public static <T> T withWorld(Function<ServerLevel, WorldPort<?>> world, Supplier<T> action) {
		return WORLD.with(world, action);
	}

	public static boolean isSearching(ServerPlayer player) {
		return SEARCHES.isSearching(player.getUUID());
	}

	/** Use of the Trail Map in hand, on the server. */
	public static InteractionResult use(ServerLevel level, ServerPlayer player, InteractionHand hand) {
		if (level.dimension() != Level.OVERWORLD) {
			player.sendOverlayMessage(WRONG_DIMENSION);
			return InteractionResult.FAIL;
		}
		player.sendOverlayMessage(SEARCHING);
		UUID id = player.getUUID();
		ItemStack map = player.getItemInHand(hand);
		Opening current = OPENINGS.get(id);
		// Holding the button uses the map again and again: the search must go on.
		if (current == null || !current.isFor(player, map)) {
			Opening opening = new Opening(player, map);
			SEARCHES.start(id, search(level, player), result -> {
				OPENINGS.remove(id);
				end(opening, result);
			});
			OPENINGS.put(id, opening);
		}
		return InteractionResult.CONSUME;
	}

	private static NearestFirstSearch<?> search(ServerLevel level, ServerPlayer player) {
		Set<String> destinations = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).listElements()
				.filter(structure -> !structure.is(EXCLUDED_DESTINATIONS))
				.map(structure -> structure.key().identifier().toString())
				.collect(Collectors.toSet());
		TrailMapSettings settings = TrailMapSettings.current();
		SearchRequest request = new SearchRequest(level.dimension().identifier().toString(), new BlockXZ(player.getBlockX(), player.getBlockZ()),
				destinations, settings.searchRadius(), settings.candidateTypes(),
				structure -> StructureMemory.of(level.getServer()).isLootedOrTargeted(structure));
		return new NearestFirstSearch<>(WORLD.get().apply(level), request, Clock.SYSTEM, RandomGenerator.getDefault());
	}

	private static void end(Opening opening, SearchResult result) {
		ServerPlayer player = opening.player();
		// Dead, gone, or replaced by a new player object after a respawn.
		if (!player.isAlive()) {
			return;
		}
		switch (result) {
			case SearchResult.Found found -> open(opening, found);
			case SearchResult.NothingFound ignored -> player.sendOverlayMessage(NOTHING_FOUND);
			case SearchResult.Cancelled ignored -> { }
		}
	}

	/** Turns the map into a filled map, or leaves it as it is if the player no longer holds it in the Overworld. */
	private static void open(Opening opening, SearchResult.Found found) {
		ServerPlayer player = opening.player();
		ServerLevel level = player.level();
		InteractionHand hand = opening.hand();
		if (hand == null) {
			player.sendOverlayMessage(INTERRUPTED);
			return;
		}
		if (level.dimension() != Level.OVERWORLD) {
			player.sendOverlayMessage(WRONG_DIMENSION);
			return;
		}
		// The search has just checked, in this same call on the server thread, that no other map leads there.
		StructureMemory.of(level.getServer()).markTargeted(found.structure());
		ItemStack filled = filledMap(level, found);
		opening.map().shrink(1);
		if (opening.map().isEmpty()) {
			player.setItemInHand(hand, filled);
		} else {
			// Only with a changed stack size: Trail Maps do not stack.
			player.getInventory().placeItemBackInInventory(filled, Prediction.SERVER_ONLY);
		}
		level.playSound(null, player, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, player.getSoundSource(), 1.0F, 1.0F);
	}

	/** A vanilla filled map centred on the structure. */
	private static ItemStack filledMap(ServerLevel level, SearchResult.Found found) {
		BlockPos pos = new BlockPos(found.pos().x(), 0, found.pos().z());
		// MapItem.create would snap the centre to the grid of the vanilla maps.
		MapItemSavedData data = MapItemSavedDataInvoker.create(pos.getX(), pos.getZ(), MAP_SCALE, true, true, false, level.dimension());
		MapId id = level.getFreeMapId();
		level.setMapData(id, data);
		MapBackground.draw(level, data);
		ItemStack map = new ItemStack(Items.FILLED_MAP);
		map.set(DataComponents.MAP_ID, id);
		MapItemSavedData.addTargetDecoration(map, pos, "+", MapDecorationTypes.RED_X);
		map.set(DataComponents.ITEM_NAME, StructureNames.of(Identifier.parse(found.structure().structureId())));
		return map;
	}

}
