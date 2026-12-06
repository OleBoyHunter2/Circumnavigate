/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.mixin.chunk;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkMap.TrackedEntity.class)
public abstract class TrackedEntityMixin {
	/**
	 * Updates an entity's player tracking based on the player's distance. Modified to support wrapped distances.
	 */
	@WrapOperation(method = "updatePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;subtract(Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/Vec3;"))
	public Vec3 unwrapVec(Vec3 playerPos, Vec3 entityPos, Operation<Vec3> original, @Local(argsOnly = true) ServerPlayer player) {
		return original.call(playerPos, player.level().getTransformer().Vector3D.unwrap(playerPos, entityPos));
	}
}
