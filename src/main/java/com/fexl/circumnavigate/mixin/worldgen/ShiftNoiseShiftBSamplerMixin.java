/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.mixin.worldgen;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.fexl.circumnavigate.processing.worldgen.WrappedWorldgen;
import net.minecraft.world.level.levelgen.synth.Noise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * {@code ShiftNoiseFunction.ShiftB} bakes a 0.25 horizontal scale directly into the noise lookup
 * ({@code noise.get(blockZ * 0.25, blockX * 0.25, 0) * 4}). Undo the scale for the horizontal axes so the torus
 * angle is the true block coordinate.
 * <p>
 * The bulk path builds a transposed volume, which already hands raw block coordinates to
 * {@link com.fexl.circumnavigate.processing.worldgen.WrappedWorldgen#addToVolume}, so only this scalar path needs
 * adjusting.
 */
@Mixin(targets = "net.minecraft.world.level.levelgen.densityfunction.generator.ShiftNoiseFunction$ShiftB$1")
public class ShiftNoiseShiftBSamplerMixin {
	@WrapOperation(
		method = "sampleValue",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/synth/Noise;get(DDD)F")
	)
	private float circumnavigate$get(Noise noise, double x, double y, double z, Operation<Float> original) {
		if (!WrappedWorldgen.isEnabled()) {
			return original.call(noise, x, y, z);
		}
		// x and y were multiplied by 0.25 by the caller; restore block space (z is always 0 here).
		return original.call(noise, x * 4.0, y * 4.0, z);
	}
}
