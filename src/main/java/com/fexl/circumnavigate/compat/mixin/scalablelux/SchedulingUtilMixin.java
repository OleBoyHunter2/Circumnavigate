/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.compat.mixin.scalablelux;

import com.fexl.circumnavigate.compat.ScalableLuxCompat;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Light tasks lock the chunks they touch. As they now reach across the world bounds, they have to lock the chunks there too,
 * or two threads could write the light of the same chunk at once. The priority has to be above that of C2ME (1100) to apply to its code.
 */
@Pseudo
@Mixin(targets = "ca.spottedleaf.starlight.common.thread.SchedulingUtil", remap = false, priority = 1200)
public class SchedulingUtilMixin {
	/** ScalableLux's own implementation, or the one C2ME replaces it with. Only one of them is ever present. */
	@WrapOperation(method = "scheduleTask", require = 1, at = {
		@At(value = "INVOKE", target = "Lca/spottedleaf/starlight/common/util/CoordinateUtils;getChunkKey(II)J"),
		@At(value = "INVOKE", target = "Lnet/minecraft/world/level/ChunkPos;pack(II)J")
	})
	private static long circumnavigate$lockWrappedChunk(int x, int z, Operation<Long> original, @Local(argsOnly = true, ordinal = 0) int engineId) {
		ChunkPos wrapped = ScalableLuxCompat.transformer(engineId).Chunk.wrap(new ChunkPos(x, z));
		return original.call(wrapped.x(), wrapped.z());
	}
}
