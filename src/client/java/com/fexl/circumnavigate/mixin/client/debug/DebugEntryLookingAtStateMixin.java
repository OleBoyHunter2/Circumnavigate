/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.mixin.client.debug;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Shows the absolute (wrapped) position of the targeted block and fluid in F3. See {@link DebugEntryPositionMixin}.
 */
@Mixin(targets = "net.minecraft.client.gui.components.debug.DebugEntryLookingAt$DebugEntryLookingAtState")
public class DebugEntryLookingAtStateMixin {
	@WrapOperation(method = "extractInfo", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;getX()I"))
	private int circumnavigate$wrapX(BlockPos pos, Operation<Integer> original, @Local(argsOnly = true) Level level) {
		return level.getTransformer().Coord.X.wrap(original.call(pos).intValue());
	}

	@WrapOperation(method = "extractInfo", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;getZ()I"))
	private int circumnavigate$wrapZ(BlockPos pos, Operation<Integer> original, @Local(argsOnly = true) Level level) {
		return level.getTransformer().Coord.Z.wrap(original.call(pos).intValue());
	}
}
