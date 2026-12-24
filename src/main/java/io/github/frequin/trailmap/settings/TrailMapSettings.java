package io.github.frequin.trailmap.settings;

import java.io.IOException;
import java.io.Reader;
import java.util.Optional;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import io.github.frequin.trailmap.TrailMap;

/**
 * Settings of the mod, read from {@code data/trail_map/settings.json} at server start and after each {@code /reload}.
 *
 * @param chance chance that a structure container receives a Trail Map, from 0 to 1
 * @param searchRadius maximum distance to the destination, in blocks
 * @param candidateTypes number of nearest structure types the destination is drawn from
 */
public record TrailMapSettings(double chance, int searchRadius, int candidateTypes) {

	private static final Identifier FILE = TrailMap.id("settings.json");
	private static final TrailMapSettings DEFAULTS = new TrailMapSettings(0.1, 2500, 3);
	private static final int MAX_SEARCH_RADIUS = 100_000;
	private static final int MAX_CANDIDATE_TYPES = 1000;

	private static volatile TrailMapSettings current = DEFAULTS;

	/** Settings of the current data load. */
	public static TrailMapSettings current() {
		return current;
	}

	public static void init() {
		ServerLifecycleEvents.SERVER_STARTING.register(server -> current = readOrKeep(server.getResourceManager(), DEFAULTS));
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> {
			if (success) {
				current = readOrKeep(server.getResourceManager(), current);
			}
		});
	}

	/** Reads the settings file, or keeps {@code previous} and logs the error if the file is absent or invalid. */
	private static TrailMapSettings readOrKeep(ResourceManager resources, TrailMapSettings previous) {
		Optional<Resource> resource = resources.getResource(FILE);
		if (resource.isEmpty()) {
			TrailMap.LOGGER.error("{} not found, keeping {}", FILE, previous);
			return previous;
		}
		try (Reader reader = resource.get().openAsReader()) {
			return parse(JsonParser.parseReader(reader));
		} catch (IOException | JsonParseException | IllegalArgumentException e) {
			TrailMap.LOGGER.error("Invalid {} in datapack {}, keeping {}: {}", FILE, resource.get().sourcePackId(), previous, e.getMessage());
			return previous;
		}
	}

	/**
	 * Missing fields take the default value.
	 *
	 * @throws IllegalArgumentException if the file is malformed or a value is out of bounds
	 */
	private static TrailMapSettings parse(JsonElement json) {
		if (!(json instanceof JsonObject root)) {
			throw new IllegalArgumentException("expected an object");
		}
		return new TrailMapSettings(
				number(root, "chance", DEFAULTS.chance, 0, 1),
				integer(root, "search_radius", DEFAULTS.searchRadius, 1, MAX_SEARCH_RADIUS),
				integer(root, "candidate_types", DEFAULTS.candidateTypes, 1, MAX_CANDIDATE_TYPES));
	}

	private static int integer(JsonObject object, String key, int fallback, int min, int max) {
		double value = number(object, key, fallback, min, max);
		if (value != Math.rint(value)) {
			throw new IllegalArgumentException(key + ": expected a whole number, got " + value);
		}
		return (int) value;
	}

	private static double number(JsonObject object, String key, double fallback, double min, double max) {
		if (!object.has(key)) {
			return fallback;
		}
		if (!(object.get(key) instanceof JsonPrimitive p) || !p.isNumber()) {
			throw new IllegalArgumentException(key + ": expected a number");
		}
		double value = p.getAsDouble();
		if (!(value >= min && value <= max)) {
			throw new IllegalArgumentException(key + ": " + value + " is out of bounds [" + min + ", " + max + "]");
		}
		return value;
	}

}
