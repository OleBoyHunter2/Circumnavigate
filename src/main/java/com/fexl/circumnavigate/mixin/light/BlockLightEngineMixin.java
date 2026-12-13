/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.mixin.light;

import com.fexl.circumnavigate.processing.WrappedLighting;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.lighting.BlockLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockLightEngine.class)
public class BlockLightEngineMixin {
	/**
	 * The chunks past the world bounds are empty. Their light must not leak into the world.
	 */
	@Inject(method = "propagateIncrease", at = @At("HEAD"), cancellable = true)
	private void circumnavigate$ignoreIncreasePastBounds(long pos, long queueEntry, int level, CallbackInfo ci) {
		if (WrappedLighting.isOver(this, pos)) ci.cancel();
	}

	@Inject(method = "propagateDecrease", at = @At("HEAD"), cancellable = true)
	private void circumnavigate$ignoreDecreasePastBounds(long pos, long queueEntry, CallbackInfo ci) {
		if (WrappedLighting.isOver(this, pos)) ci.cancel();
	}

	@WrapOperation(method = {"propagateIncrease", "propagateDecrease"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;offset(JLnet/minecraft/core/Direction;)J"))
	private long circumnavigate$wrapOffset(long pos, Direction direction, Operation<Long> original) {
		return WrappedLighting.wrap(this, original.call(pos, direction));
	}

	@Inject(method = "propagateLightSources", at = @At("RETURN"))
	private void circumnavigate$collectLightAcrossBounds(ChunkPos chunkPos, CallbackInfo ci) {
		WrappedLighting.collectLightAcrossBounds(this, chunkPos);
	}
}
