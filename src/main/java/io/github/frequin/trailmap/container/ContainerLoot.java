package io.github.frequin.trailmap.container;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import io.github.frequin.trailmap.TrailMap;
import io.github.frequin.trailmap.domain.ChunkCoord;
import io.github.frequin.trailmap.domain.StructureKey;
import io.github.frequin.trailmap.item.ModItems;
import io.github.frequin.trailmap.memory.StructureMemory;
import io.github.frequin.trailmap.settings.TrailMapSettings;

/**
 * When a structure container generates its loot, the structure becomes looted, and one draw after the vanilla loot may add a Trail Map. Loot tables are
 * never modified.
 */
public final class ContainerLoot {

	/** Block containers that can receive a Trail Map, and make their structure looted when they generate their loot. No other block does. */
	public static final TagKey<Block> CONTAINERS = TagKey.create(Registries.BLOCK, TrailMap.id("containers"));

	/** Container entities that can receive a Trail Map, and make their structure looted when they generate their loot. No other entity does. */
	public static final TagKey<EntityType<?>> CONTAINER_ENTITIES = TagKey.create(Registries.ENTITY_TYPE, TrailMap.id("container_entities"));

	/**
	 * Structures whose pieces do not cover their containers vertically: some place chests below their piece's box, others
	 * are generated at another height than the one their pieces are saved with. Only the horizontal position counts there.
	 */
	public static final TagKey<Structure> CONTAINERS_AT_ANY_HEIGHT = TagKey.create(Registries.STRUCTURE, TrailMap.id("containers_at_any_height"));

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
		List<StructureKey> structures = structuresAt(level, pos);
		// Looted even if the loot is empty or the draw fails.
		structures.forEach(StructureMemory.of(level.getServer())::markLooted);
		if (!structures.isEmpty() && !container.isEmpty()) {
			drawTrailMap(container, level.getRandom());
		}
	}

	/** Every structure whose container this position can be: several may overlap there. */
	private static List<StructureKey> structuresAt(ServerLevel level, BlockPos pos) {
		StructureManager manager = level.structureManager();
		Registry<Structure> registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		List<StructureKey> structures = new ArrayList<>();
		for (StructureStart start : manager.startsForStructure(pos.getX() >> 4, pos.getZ() >> 4, structure -> true)) {
			if (hasPieceAt(start, pos, registry.wrapAsHolder(start.getStructure()).is(CONTAINERS_AT_ANY_HEIGHT))) {
				registry.getResourceKey(start.getStructure()).ifPresent(structure -> structures.add(new StructureKey(level.dimension().identifier().toString(),
						structure.identifier().toString(), new ChunkCoord(start.getChunkPos().x(), start.getChunkPos().z()))));
			}
		}
		return structures;
	}

	private static boolean hasPieceAt(StructureStart start, BlockPos pos, boolean atAnyHeight) {
		return start.getPieces().stream().map(StructurePiece::getBoundingBox)
				.anyMatch(box -> box.isInside(pos.getX(), atAnyHeight ? box.minY() : pos.getY(), pos.getZ()));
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
