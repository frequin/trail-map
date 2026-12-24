package io.github.frequin.trailmap.map;

import java.util.BitSet;
import java.util.concurrent.CompletableFuture;

import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Util;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import io.github.frequin.trailmap.TrailMap;

/**
 * Draws seas and coasts on a map of unexplored land, in the style of the vanilla explorer maps.
 *
 * <p>{@code MapItem.renderBiomePreviewMap} does the same on the server thread, where its 16,384 biomes take longer than
 * a tick. Here they are read in the background, and the drawing reaches the map a few ticks later.
 */
final class MapBackground {

	private static final int SIZE = 128;

	private MapBackground() {
	}

	static void draw(ServerLevel level, MapItemSavedData map) {
		CompletableFuture.supplyAsync(() -> drawing(water(level, map)), Util.backgroundExecutor())
				.thenAcceptAsync(drawing -> apply(drawing, map), level.getServer())
				.exceptionally(e -> {
					TrailMap.LOGGER.warn("Could not draw the background of a map", e);
					return null;
				});
	}

	/** Pixels whose biome is water, read from the generator only: no chunk is loaded. */
	private static BitSet water(ServerLevel level, MapItemSavedData map) {
		// A sampler with caches serves one thread only, hence a new one.
		BiomeResolver biomes = level.getChunkSource().getGenerator().getBiomeSource()
				.createResolver(level.getChunkSource().randomState().createClimateSampler(SamplerContext.builder().enableCaches().build()));
		int blocksPerPixel = 1 << map.scale;
		int minX = map.centerX - SIZE / 2 * blocksPerPixel;
		int minZ = map.centerZ - SIZE / 2 * blocksPerPixel;
		int quartY = QuartPos.fromBlock(level.getSeaLevel());
		BitSet water = new BitSet(SIZE * SIZE);
		for (int y = 0; y < SIZE; y++) {
			for (int x = 0; x < SIZE; x++) {
				water.set(x + y * SIZE, biomes.getNoiseBiome(QuartPos.fromBlock(minX + x * blocksPerPixel), quartY, QuartPos.fromBlock(minZ + y * blocksPerPixel))
						.is(BiomeTags.WATER_ON_MAP_OUTLINES));
			}
		}
		return water;
	}

	/** Colour of each pixel, 0 where nothing is drawn: a brown coast, an orange shore, then waves on every other row. */
	private static byte[] drawing(BitSet water) {
		byte[] colors = new byte[SIZE * SIZE];
		for (int y = 1; y < SIZE - 1; y++) {
			for (int x = 1; x < SIZE - 1; x++) {
				int pixel = x + y * SIZE;
				int waterAround = 0;
				for (int row = -SIZE; row <= SIZE; row += SIZE) {
					waterAround += water.get(pixel + row - 1, pixel + row + 2).cardinality();
				}
				if (!water.get(pixel)) {
					if (waterAround > 0) {
						colors[pixel] = MapColor.COLOR_BROWN.getPackedId(waterAround > 3 ? MapColor.Brightness.NORMAL : MapColor.Brightness.LOWEST);
					}
				} else if (waterAround < 9) {
					colors[pixel] = MapColor.COLOR_ORANGE.getPackedId(waterAround > 6 ? MapColor.Brightness.NORMAL : MapColor.Brightness.LOW);
				} else if (y % 2 == 0) {
					colors[pixel] = MapColor.COLOR_ORANGE.getPackedId(wave(x, y));
				}
			}
		}
		return colors;
	}

	/** Bands of light and shade that sway from row to row. */
	private static MapColor.Brightness wave(int x, int y) {
		int band = Math.floorMod(x + (int) Math.round(6 * Math.sin(y)), 40) / 8;
		return switch (band) {
			case 0, 4 -> MapColor.Brightness.LOW;
			case 2 -> MapColor.Brightness.HIGH;
			default -> MapColor.Brightness.NORMAL;
		};
	}

	/** Leaves the pixels a player has explored in the meantime. */
	private static void apply(byte[] drawing, MapItemSavedData map) {
		for (int pixel = 0; pixel < drawing.length; pixel++) {
			if (drawing[pixel] != 0 && map.colors[pixel] == 0) {
				map.setColor(pixel % SIZE, pixel / SIZE, drawing[pixel]);
			}
		}
	}

}
