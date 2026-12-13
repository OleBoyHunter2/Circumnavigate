/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.compat.mixin.c2me;

import com.fexl.circumnavigate.core.DimensionTransformer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/**
 * C2ME replaces the vanilla player loading tickets with its own loader, which spirals around the player in raw chunk
 * coordinates. Wrap them so the chunks on the other side of the world bounds are loaded, instead of those past them.
 */
@Pseudo
@Mixin(targets = "com.ishland.c2me.notickvd.common.PlayerNoTickLoader", remap = false)
public class PlayerNoTickLoaderMixin {
	@Shadow @Final private ChunkMap tacs;

	@WrapOperation(method = "addOneTicket", at = @At(value = "INVOKE", target = "Lcom/ishland/c2me/notickvd/common/iterators/ChunkIterator;next()Ljava/lang/Object;"))
	private Object circumnavigate$wrapLoadedChunk(@Coerce Object iterator, Operation<Object> original) {
		return this.tacs.level.getTransformer().Chunk.wrap((ChunkPos) original.call(iterator));
	}

	/**
	 * The loaded chunks are stored wrapped, so a chunk is in range if any of its copies next to the world is.
	 */
	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lcom/ishland/c2me/notickvd/common/iterators/ChunkIterator;isInRange(II)Z"))
	private boolean circumnavigate$isWrappedInRange(@Coerce Object iterator, int x, int z, Operation<Boolean> original) {
		if (original.call(iterator, x, z)) {
			return true;
		}

		DimensionTransformer transformer = this.tacs.level.getTransformer();
		if (!transformer.isWrapped()) {
			return false;
		}

		for (int copyX = -1; copyX <= 1; copyX++) {
			for (int copyZ = -1; copyZ <= 1; copyZ++) {
				if ((copyX != 0 || copyZ != 0) && original.call(iterator, x + copyX * transformer.xWidth, z + copyZ * transformer.zWidth)) {
					return true;
				}
			}
		}
		return false;
	}
}
