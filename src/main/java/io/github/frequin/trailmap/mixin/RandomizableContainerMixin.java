package io.github.frequin.trailmap.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;

import io.github.frequin.trailmap.container.ContainerLoot;

/** Reports the block containers (chests, barrels…) that have just generated their vanilla loot. */
@Mixin(RandomizableContainer.class)
public interface RandomizableContainerMixin {

	@WrapOperation(method = "unpackLootTable", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/storage/loot/LootTable;fill(Lnet/minecraft/world/Container;Lnet/minecraft/world/level/storage/loot/LootParams;J)V"))
	private void trailMap$afterLoot(LootTable table, Container container, LootParams params, long seed, Operation<Void> original) {
		original.call(table, container, params, seed);
		if ((Object) this instanceof BlockEntity blockEntity) {
			ContainerLoot.generated(blockEntity);
		}
	}
}
