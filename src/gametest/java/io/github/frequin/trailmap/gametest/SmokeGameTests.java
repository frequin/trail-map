package io.github.frequin.trailmap.gametest;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.gametest.framework.GameTestHelper;

import io.github.frequin.trailmap.TrailMap;

/** The mod loads on a dedicated server with Fabric API alone. */
public class SmokeGameTests {

	@GameTest
	public void theModLoadsOnItsOwn(GameTestHelper helper) {
		helper.assertTrue(FabricLoader.getInstance().isModLoaded(TrailMap.MOD_ID), "trail_map is not loaded");
		helper.succeed();
	}

}
