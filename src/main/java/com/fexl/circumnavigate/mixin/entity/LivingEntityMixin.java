/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.mixin.entity;

import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.fexl.circumnavigate.core.DimensionTransformer;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Fix knockback miscalculation
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    @Unique private double deltaX;
    @Unique private double deltaZ;

    /**
     * 26.3 moved the vanilla knockback direction math out of {@code hurt} into
     * {@code dealDefaultKnockback}. Capture the wrapped delta right before the knockback call.
     */
    @Inject(method = "dealDefaultKnockback", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;knockback(DDDLnet/minecraft/world/damagesource/DamageSource;F)V"))
    public void wrapDelta(DamageSource source, float amount, boolean blocked, CallbackInfo ci) {
        Entity thiz = (Entity) (Object) this;
        Entity enemy = source.getEntity();
        if (enemy == null) return;

        DimensionTransformer transformer = enemy.level().getTransformer().SSO();
        deltaX = transformer.Coord.X.deltaFromBounds(thiz.getX(), enemy.getX());
        deltaZ = transformer.Coord.Z.deltaFromBounds(thiz.getZ(), enemy.getZ());

        // Vanilla parity code
        while (deltaX * deltaX + deltaZ * deltaZ < 1.0E-4) {
            deltaX = (Math.random() - Math.random()) * 0.01;
            deltaZ = (Math.random() - Math.random()) * 0.01;
        }
    }

    @WrapMethod(method = "knockback(DDDLnet/minecraft/world/damagesource/DamageSource;F)V")
    public void wrapDistance1(double strength, double x, double z, DamageSource source, float damage, Operation<Void> original) {
        // In case this method would be called from somewhere else
        if (deltaX != 0 || deltaZ != 0) {
            x = deltaX;
            z = deltaZ;
        }

        original.call(strength, x, z, source, damage);
    }

    @WrapMethod(method = "indicateDamage")
    public void wrapDistance2(double x, double z, Operation<Void> original) {
        // In case this method would be called from somewhere else
        if (deltaX != 0 || deltaZ != 0) {
            x = deltaX;
            z = deltaZ;
        }

        original.call(x, z);
    }

	@WrapOperation(method = "hasLineOfSight(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/ClipContext$Block;Lnet/minecraft/world/level/ClipContext$Fluid;D)Z", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;distanceTo(Lnet/minecraft/world/phys/Vec3;)D"))
	public double modifyDistTo(Vec3 instance, Vec3 vec, Operation<Double> original) {
		LivingEntity thiz = (LivingEntity) (Object) this;
		return original.call(thiz.level().getTransformer().Vector3D.unwrap(vec, instance), vec);
	}
}
