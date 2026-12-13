/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.mixin.interfaceInjects;

import com.fexl.circumnavigate.core.DimensionTransformer;
import com.fexl.circumnavigate.injected.ServerPlayerInjector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public class PlayerClientInjectorMixin implements ServerPlayerInjector {
	@Unique
	private double clientX = ((ServerPlayer)(Object)this).getX();
	@Unique
	private double clientZ = ((ServerPlayer)(Object)this).getZ();

	/**
	 * Clients only send their position while they move on their own. Otherwise, follow them from the last known one.
	 */
	@Inject(method = "doTick", at = @At("HEAD"))
	private void followVehicle(CallbackInfo ci) {
		ServerPlayer player = (ServerPlayer) (Object) this;
		if (!player.isPassenger() && player.getCamera() == player) return;

		DimensionTransformer transformer = player.level().getTransformer();
		clientX = transformer.Coord.X.unwrap(clientX, player.getX());
		clientZ = transformer.Coord.Z.unwrap(clientZ, player.getZ());
	}

	@Override
	public double getClientX() { return clientX; }

	@Override
	public double getClientZ() {
		return clientZ;
	}

	@Override
	public ChunkPos getClientChunk() { return new ChunkPos(Mth.floor(clientX / 16.0), Mth.floor(clientZ / 16.0)); }

	@Override
	public BlockPos getClientBlock() { return new BlockPos(Mth.floor(clientX), ((ServerPlayer)(Object)this).blockPosition().getY(), Mth.floor(clientZ)); }

	@Override
	public Vec3 getClientPosition() { return new Vec3(clientX, ((ServerPlayer)(Object)this).position().y, clientZ); }

	@Override
	public void setClientX(double clientX) {
		this.clientX = clientX;
	}

	@Override
	public void setClientZ(double clientZ) {
		this.clientZ = clientZ;
	}

}
