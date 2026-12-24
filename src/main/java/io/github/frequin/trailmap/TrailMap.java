package io.github.frequin.trailmap;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;

import io.github.frequin.trailmap.item.ModItems;
import io.github.frequin.trailmap.map.TrailMapOpening;
import io.github.frequin.trailmap.settings.TrailMapSettings;

public class TrailMap implements ModInitializer {

	public static final String MOD_ID = "trail_map";
	public static final Logger LOGGER = LogManager.getLogger(MOD_ID);

	/** Identifier {@code trail_map:<path>}. */
	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		ModItems.init();
		TrailMapSettings.init();
		TrailMapOpening.init();
		LOGGER.info("Trail Map loaded");
	}

}
