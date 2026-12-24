package io.github.frequin.trailmap.gametest;

import java.util.List;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;

import io.github.frequin.trailmap.TrailMap;

/** The unopened Trail Map exists, with its stack size, rarity, tooltip and creative tab. */
public class ItemsGameTests {

	private static ItemStack trailMap(GameTestHelper helper) {
		Identifier id = TrailMap.id("trail_map");
		helper.assertTrue(BuiltInRegistries.ITEM.containsKey(id), id + " is not registered");
		return new ItemStack(BuiltInRegistries.ITEM.getValue(id));
	}

	@GameTest
	public void trailMapStacksBy1AndIsCommon(GameTestHelper helper) {
		ItemStack stack = trailMap(helper);
		helper.assertTrue(stack.getMaxStackSize() == 1, "Trail Map stacks by " + stack.getMaxStackSize());
		helper.assertTrue(stack.get(DataComponents.RARITY) == Rarity.COMMON, "Trail Map rarity " + stack.get(DataComponents.RARITY));
		helper.succeed();
	}

	@GameTest
	public void trailMapHasItsTooltip(GameTestHelper helper) {
		String key = "item.trail_map.trail_map.tooltip";
		List<Component> lines = trailMap(helper).getTooltipLines(Item.TooltipContext.EMPTY, null, TooltipFlag.NORMAL);
		boolean found = lines.stream().anyMatch(line -> line.getContents() instanceof TranslatableContents t && t.getKey().equals(key));
		helper.assertTrue(found, "Trail Map tooltip lacks " + key + ": " + lines);
		helper.succeed();
	}

	@GameTest
	public void trailMapIsInTheToolsAndUtilitiesTab(GameTestHelper helper) {
		CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.getValueOrThrow(CreativeModeTabs.TOOLS_AND_UTILITIES);
		tab.buildContents(new CreativeModeTab.ItemDisplayParameters(helper.getLevel().enabledFeatures(), false, helper.getLevel().registryAccess()));
		helper.assertTrue(tab.contains(trailMap(helper)), "Trail Map is not in the tools and utilities tab");
		helper.succeed();
	}

}
