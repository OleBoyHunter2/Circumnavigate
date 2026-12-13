/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.compat.mixin.scalablelux;

import com.fexl.circumnavigate.compat.ScalableLuxCompat;
import com.fexl.circumnavigate.core.DimensionTransformer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/**
 * ScalableLux replaces the vanilla light engines (and with them Circumnavigate's light mixins). It copies the chunks around
 * the one being lit into a cache and only works on that, so handing it the chunks from across the world bounds is enough.
 */
@Pseudo
@Mixin(targets = "ca.spottedleaf.starlight.common.light.StarLightEngine", remap = false)
public abstract class StarLightEngineMixin {
	@Shadow @Final protected Level world;

	@WrapOperation(method = "setupCaches", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LightChunkGetter;getChunkForLighting(II)Lnet/minecraft/world/level/chunk/LightChunk;"))
	private LightChunk circumnavigate$getWrappedChunk(LightChunkGetter getter, int x, int z, Operation<LightChunk> original, @Local(argsOnly = true, ordinal = 0) int centerX, @Local(argsOnly = true, ordinal = 2) int centerZ) {
		DimensionTransformer transformer = ScalableLuxCompat.transformer(this.world);
		if (circumnavigate$isOver(transformer, x, z) && !circumnavigate$isOver(transformer, centerX >> 4, centerZ >> 4)) {
			LightChunk wrapped = original.call(getter, transformer.Chunk.X.wrap(x), transformer.Chunk.Z.wrap(z));
			if (wrapped != null) {
				return wrapped;
			}
		}
		return original.call(getter, x, z);
	}

	/**
	 * The chunks past the world bounds are empty, so sky light would leak out of them into the caves at the bounds.
	 */
	@WrapOperation(method = "setupCaches", at = @At(value = "INVOKE", target = "Lca/spottedleaf/starlight/common/light/StarLightEngine;canUseChunk(Lnet/minecraft/world/level/chunk/ChunkAccess;)Z"))
	private boolean circumnavigate$ignoreChunksPastBounds(@Coerce Object engine, ChunkAccess chunk, Operation<Boolean> original, @Local(argsOnly = true, ordinal = 0) int centerX, @Local(argsOnly = true, ordinal = 2) int centerZ) {
		DimensionTransformer transformer = ScalableLuxCompat.transformer(this.world);
		return circumnavigate$isOver(transformer, chunk.getPos().x(), chunk.getPos().z()) == circumnavigate$isOver(transformer, centerX >> 4, centerZ >> 4)
			&& original.call(engine, chunk);
	}

	@WrapOperation(method = "updateVisible", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/SectionPos;of(III)Lnet/minecraft/core/SectionPos;"))
	private SectionPos circumnavigate$notifyWrappedSection(int x, int y, int z, Operation<SectionPos> original) {
		DimensionTransformer transformer = ScalableLuxCompat.transformer(this.world);
		return original.call(transformer.Chunk.X.wrap(x), y, transformer.Chunk.Z.wrap(z));
	}

	@Unique
	private static boolean circumnavigate$isOver(DimensionTransformer transformer, int x, int z) {
		return transformer.Chunk.X.isOver(x) || transformer.Chunk.Z.isOver(z);
	}
}
