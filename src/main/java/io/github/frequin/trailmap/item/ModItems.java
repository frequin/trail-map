package io.github.frequin.trailmap.item;

import java.util.function.Function;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;

import io.github.frequin.trailmap.TrailMap;

/** The mod's items: the unopened Trail Map. */
public final class ModItems {

	/** Unopened Trail Map. */
	public static final Item TRAIL_MAP = register("trail_map", TrailMapItem::new,
		new Item.Properties().stacksTo(1).rarity(Rarity.COMMON));

	private ModItems() {
	}

	/** Registers the items (class loading) and adds them to the creative tabs. */
	public static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> output.insertAfter(Items.MAP, TRAIL_MAP));
	}

	private static Item register(String path, Function<Item.Properties, Item> factory, Item.Properties properties) {
		Identifier id = TrailMap.id(path);
		Item item = factory.apply(properties.setId(ResourceKey.create(Registries.ITEM, id)));
		return Registry.register(BuiltInRegistries.ITEM, id, item);
	}

}
