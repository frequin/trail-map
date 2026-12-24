package io.github.frequin.trailmap.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/** Creates map data centred on any block: {@code MapItemSavedData.createFresh} snaps the centre to a grid. */
@Mixin(MapItemSavedData.class)
public interface MapItemSavedDataInvoker {

	@Invoker("<init>")
	static MapItemSavedData create(int centerX, int centerZ, byte scale, boolean trackingPosition, boolean unlimitedTracking, boolean locked, ResourceKey<Level> dimension) {
		throw new AssertionError();
	}
}
