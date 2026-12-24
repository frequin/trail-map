package io.github.frequin.trailmap.container;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

import io.github.frequin.trailmap.TrailMap;
import io.github.frequin.trailmap.item.ModItems;
import io.github.frequin.trailmap.settings.TrailMapSettings;

/**
 * When a structure container generates its loot, one draw after the vanilla loot may add a Trail Map. Loot tables are
 * never modified.
 */
public final class ContainerLoot {

	/** Block containers that can receive a Trail Map. */
	public static final TagKey<Block> CONTAINERS = TagKey.create(Registries.BLOCK, TrailMap.id("containers"));

	/** Container entities that can receive a Trail Map. */
	public static final TagKey<EntityType<?>> CONTAINER_ENTITIES = TagKey.create(Registries.ENTITY_TYPE, TrailMap.id("container_entities"));

	private ContainerLoot() {
	}

	/** Block container that has just generated its vanilla loot. */
	public static void generated(BlockEntity container) {
		if (container.getLevel() instanceof ServerLevel level && container.getBlockState().is(CONTAINERS)) {
			generated((Container) container, level, container.getBlockPos());
		}
	}

	/** Container entity that has just generated its vanilla loot. */
	public static void generated(Entity container) {
		if (container.level() instanceof ServerLevel level && container.is(CONTAINER_ENTITIES)) {
			generated((Container) container, level, container.blockPosition());
		}
	}

	private static void generated(Container container, ServerLevel level, BlockPos pos) {
		StructureInstance.at(level, pos).ifPresent(structure -> {
			// Everything known about the structure at this point holds even if the loot is empty or the draw fails.
			if (!container.isEmpty()) {
				drawTrailMap(container, level.getRandom());
			}
		});
	}

	private static void drawTrailMap(Container container, RandomSource random) {
		if (random.nextDouble() >= TrailMapSettings.current().chance()) {
			return;
		}
		List<Integer> slots = emptySlots(container);
		if (!slots.isEmpty()) {
			container.setItem(slots.get(random.nextInt(slots.size())), new ItemStack(ModItems.TRAIL_MAP));
		}
	}

	/** Empty slots of the container. If there are none, tries to free one by merging two stacks of its loot. */
	private static List<Integer> emptySlots(Container container) {
		List<Integer> slots = new ArrayList<>();
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			if (container.getItem(slot).isEmpty()) {
				slots.add(slot);
			}
		}
		if (slots.isEmpty()) {
			freeSlotByMerging(container).ifPresent(slots::add);
		}
		return slots;
	}

	/** Merges the first two stacks of the same item that fit in one, and returns the freed slot. */
	private static OptionalInt freeSlotByMerging(Container container) {
		for (int into = 0; into < container.getContainerSize(); into++) {
			ItemStack target = container.getItem(into);
			for (int from = into + 1; from < container.getContainerSize(); from++) {
				ItemStack source = container.getItem(from);
				int total = target.getCount() + source.getCount();
				if (ItemStack.isSameItemSameComponents(target, source) && total <= container.getMaxStackSize(target)) {
					container.setItem(into, target.copyWithCount(total));
					container.setItem(from, ItemStack.EMPTY);
					return OptionalInt.of(from);
				}
			}
		}
		return OptionalInt.empty();
	}
}
