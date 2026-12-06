/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.mixin.light;

import com.fexl.circumnavigate.processing.WrappedLighting;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.lighting.SkyLightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyLightEngine.class)
public class SkyLightEngineMixin {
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

	/**
	 * The height from which sky light enters a neighboring column.
	 */
	@ModifyVariable(method = "getChunkSources", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private int circumnavigate$wrapSourceX(int x) {
		return WrappedLighting.transformer(this).Chunk.X.wrap(x);
	}

	@ModifyVariable(method = "getChunkSources", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private int circumnavigate$wrapSourceZ(int z) {
		return WrappedLighting.transformer(this).Chunk.Z.wrap(z);
	}
}
