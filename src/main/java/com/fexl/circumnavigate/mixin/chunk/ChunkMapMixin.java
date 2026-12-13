/* SPDX-License-Identifier: AGPL-3.0-only */

package com.fexl.circumnavigate.mixin.chunk;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.fexl.circumnavigate.accessors.TransformerAccessor;
import com.fexl.circumnavigate.core.DimensionTransformer;
import com.fexl.circumnavigate.storage.TransformerRequests;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkMap.class)
public abstract class ChunkMapMixin {

	@Final @Shadow public ServerLevel level;

	/**
	 * The view center from before the current {@code applyChunkTrackingView} call, used to detect large jumps.
	 */
	@Unique private ChunkPos circumnavigate$previousViewCenter;
	
	/**
	 * Players will track wrapped chunks as part of their tracking view.
	 */
	@Inject(method = "isChunkTracked", at = @At("HEAD"), cancellable = true)
	public void isChunkTracked(ServerPlayer player, int x, int z, CallbackInfoReturnable<Boolean> cir) {
		DimensionTransformer transformer = player.level().getTransformer();

		//Stores the serverLevel for usage further down the call chain where it was not passed.
		TransformerRequests.chunkMapTransformer.set(transformer);

		cir.setReturnValue(player.getChunkTrackingView().contains(x, z) && !player.connection.chunkSender.isPending(ChunkPos.pack(transformer.Chunk.X.unwrap(player.getClientChunk().x(), x), transformer.Chunk.Z.unwrap(player.getClientChunk().z(), z))));
	}

	/**
	 * Gives ChunkTrackingView.Positioned instances a WorldTransformer when they are created (this is the only place they are created)
	 */
	@WrapOperation(method = "updateChunkTracking", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkTrackingView;of(Lnet/minecraft/world/level/ChunkPos;I)Lnet/minecraft/server/level/ChunkTrackingView;"))
	public ChunkTrackingView setChunkTransformer(ChunkPos center, int viewDistance, Operation<ChunkTrackingView> original) {
		ChunkTrackingView.Positioned newView = (ChunkTrackingView.Positioned) original.call(center, viewDistance);
		((TransformerAccessor) (Object) newView).setTransformer(level.getTransformer());
		return newView;
	}

	/**
	 * Stores the serverLevel for usage further down the call chain and remembers the view center so a large
	 * jump can be detected after the view has been applied.
	 */
	@Inject(method = "onChunkReadyToSend", at = @At("HEAD"))
	public void captureLevel(CallbackInfo ci) {
		TransformerRequests.chunkMapTransformer.set(this.level.getTransformer());
	}

	/**
	 * Stores the serverLevel for usage further down the call chain where it was not passed.
	 */
	@Inject(method = "applyChunkTrackingView", at = @At("HEAD"))
	public void captureLevel(ServerPlayer player, ChunkTrackingView chunkTrackingView, CallbackInfo ci) {
		TransformerRequests.chunkMapTransformer.set(player.level().getTransformer());
		circumnavigate$previousViewCenter = player.getChunkTrackingView() instanceof ChunkTrackingView.Positioned positioned ? positioned.center() : null;
	}

	/**
	 * Chunk packets are sent at client coordinates relative to the player's client chunk. When the client is
	 * teleported far enough, chunks that never left the server's tracking view can still cross to the other side
	 * of the wrap and therefore need a different client coordinate. Vanilla {@code difference} only sends chunks
	 * that entered the view, so those chunks would be dropped by the client's chunk storage and never re-sent,
	 * leaving holes at the seam. Re-sending the whole view after a large jump fixes the client coordinates.
	 */
	@Inject(method = "applyChunkTrackingView", at = @At("TAIL"))
	public void resendAfterClientJump(ServerPlayer player, ChunkTrackingView chunkTrackingView, CallbackInfo ci) {
		ChunkPos previousCenter = circumnavigate$previousViewCenter;
		circumnavigate$previousViewCenter = null;

		if (previousCenter == null || !(chunkTrackingView instanceof ChunkTrackingView.Positioned positioned)) return;

		DimensionTransformer transformer = player.level().getTransformer();
		if (!transformer.isWrapped()) return;

		int dx = Math.abs(positioned.center().x() - previousCenter.x());
		int dz = Math.abs(positioned.center().z() - previousCenter.z());
		dx = Math.min(dx, transformer.xWidth - dx);
		dz = Math.min(dz, transformer.zWidth - dz);

		//A one chunk move can happen during normal movement and cannot flip a chunk that is still in view.
		if (dx <= 2 && dz <= 2) return;

		chunkTrackingView.forEach(chunkPos -> {
			LevelChunk chunk = ((ChunkMap) (Object) this).getChunkToSend(chunkPos.pack());
			if (chunk != null) player.connection.chunkSender.markChunkPendingToSend(chunk);
		});
	}

	/**
	 * Support wrapped distances as closest Euclidean distance.
	 */
	@Inject(method = "euclideanDistanceSquared", at = @At("HEAD"), cancellable = true)
    private static void euclideanDistanceSquared(ChunkPos chunkPos, net.minecraft.world.phys.Vec3 pos, CallbackInfoReturnable<Double> cir) {
		double d = SectionPos.sectionToBlockCoord(chunkPos.x(), 8);
		double e = SectionPos.sectionToBlockCoord(chunkPos.z(), 8);

		cir.setReturnValue(TransformerRequests.chunkMapTransformer.get().Coord.sqrDistToBounds(pos.x, 0, pos.z, d, 0, e));
	}
}
