/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.mixin.client.debug;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.components.debug.DebugEntryPosition;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Shows the absolute (wrapped) position in F3.
 * <p>
 * The client position is deliberately continuous across the world bounds, so it keeps growing with every lap
 * around the world. Only the displayed values are wrapped here. This is done in the vanilla entry, as custom F3
 * profiles (common in modpacks) do not contain Circumnavigate's own entry.
 */
@Mixin(DebugEntryPosition.class)
public class DebugEntryPositionMixin {
	@WrapOperation(method = "display", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getX()D"))
	private double circumnavigate$wrapX(Entity entity, Operation<Double> original) {
		return entity.level().getTransformer().Coord.X.wrap(original.call(entity).doubleValue());
	}

	@WrapOperation(method = "display", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getZ()D"))
	private double circumnavigate$wrapZ(Entity entity, Operation<Double> original) {
		return entity.level().getTransformer().Coord.Z.wrap(original.call(entity).doubleValue());
	}

	/**
	 * The block, chunk and region values are all derived from this position.
	 */
	@WrapOperation(method = "display", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;blockPosition()Lnet/minecraft/core/BlockPos;"))
	private BlockPos circumnavigate$wrapBlockPos(Entity entity, Operation<BlockPos> original) {
		return entity.level().getTransformer().Block.wrap(original.call(entity));
	}
}
