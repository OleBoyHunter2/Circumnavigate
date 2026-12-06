/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.mixin.light;

import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LightEngine.class)
public interface LightEngineAccessor {
	@Accessor LightChunkGetter getChunkSource();

	@Accessor("storage") LayerLightSectionStorage<?> circumnavigate$getStorage();

	@Invoker("enqueueIncrease") void circumnavigate$enqueueIncrease(long blockPos, long queueEntry);
}
