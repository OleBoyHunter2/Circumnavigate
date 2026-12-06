/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.mixin.client;

import com.fexl.circumnavigate.core.DimensionTransformer;
import com.fexl.circumnavigate.storage.TransformerRequests;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SectionOcclusionGraph.class)
public class SectionOcclusionGraphMixin {
	/**
	 * ChunkTrackingView is mainly used server-side. This is the only usage of it client-side. Because the server and client do not handle chunks in the same way, they cannot use the same code.
	 * 26.3 packs both section positions into longs; the actual distance check still runs through
	 * {@code ChunkTrackingView.isInViewDistance}, which is already wrapped.
	 */
	@Inject(method = "isInViewDistance(JJ)Z", at = @At("HEAD"))
	public void isInViewDistance(long cameraSectionNode, long sectionNode, CallbackInfoReturnable<Boolean> cir) {
		TransformerRequests.chunkMapTransformer.set(Minecraft.getInstance().level != null ? Minecraft.getInstance().level.getTransformer() : DimensionTransformer.DISABLED);
	}
}
