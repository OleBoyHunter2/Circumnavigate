/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.fexl.circumnavigate.processing.AABBWrapped;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 26.3 renamed the old {@code canInteractWithBlock}/{@code canInteractWithEntity} helpers to
 * {@code isWithinBlockInteractionRange}/{@code isWithinEntityInteractionRange}.
 */
@Mixin(Player.class)
public class PlayerMixin {
	Player thiz = (Player) (Object) this;

	@WrapOperation(method = "isWithinEntityInteractionRange(Lnet/minecraft/world/phys/AABB;D)Z", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;distanceToSqr(Lnet/minecraft/world/phys/Vec3;)D"))
	public double canInteractWithEntity(AABB instance, Vec3 vec, Operation<Double> original) {
		return original.call(new AABBWrapped(instance, thiz.level().getTransformer().SSO()), vec);
	}

	@WrapOperation(method = "isWithinBlockInteractionRange", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;distanceToSqr(Lnet/minecraft/world/phys/Vec3;)D"))
	public double canInteractWithBlock(AABB instance, Vec3 vec, Operation<Double> original) {
		return original.call(new AABBWrapped(instance, thiz.level().getTransformer().SSO()), vec);
	}
}
