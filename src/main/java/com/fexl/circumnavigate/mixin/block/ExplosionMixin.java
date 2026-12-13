/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.mixin.block;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.fexl.circumnavigate.core.DimensionTransformer;
import com.fexl.circumnavigate.processing.WrappedEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

/**
 * Explosions are resolved server-side in 26.3 ({@code Explosion} is an interface implemented by
 * {@link ServerExplosion}), so the wrapping hooks live here.
 */
@Mixin(ServerExplosion.class)
public class ExplosionMixin {
	@Final @Shadow private ServerLevel level;
	@Final @Shadow private Vec3 center;

	@WrapOperation(method = "calculateExplodedPositions", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;containing(DDD)Lnet/minecraft/core/BlockPos;"))
	public BlockPos wrapBlockPos(double x, double y, double z, Operation<BlockPos> original) {
		return level.getTransformer().SSO().Block.wrap(original.call(x, y, z));
	}

	/**
	 * Explosions also reach the entities across the world bounds.
	 */
	@WrapOperation(method = "hurtEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
	public List<Entity> getWrappedEntities(ServerLevel level, Entity source, AABB area, Operation<List<Entity>> original) {
		return WrappedEntities.get(level, area, box -> original.call(level, source, box));
	}

	/**
	 * The rays from the entity to the center must not cross the whole world.
	 */
	@ModifyVariable(method = "getSeenPercent", at = @At("HEAD"), argsOnly = true)
	private static Vec3 unwrapSeenCenter(Vec3 center, @Local(argsOnly = true) Entity entity) {
		return entity.level().getTransformer().SSO().Vector3D.unwrap(entity.position(), center);
	}

	/**
	 * Measures from the copy of the explosion center closest to the entity.
	 */
	@WrapOperation(method = "hurtEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;distanceToSqr(Lnet/minecraft/world/phys/Vec3;)D"))
	public double unwrapEntityDistance(Entity entity, Vec3 center, Operation<Double> original) {
		DimensionTransformer transformer = level.getTransformer().SSO();
		double x = transformer.Coord.X.unwrap(entity.getX(), center.x);
		double z = transformer.Coord.Z.unwrap(entity.getZ(), center.z);
		return original.call(entity, new Vec3(x, center.y, z));
	}

	@WrapOperation(method = "hurtEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getEyePosition()Lnet/minecraft/world/phys/Vec3;"))
	public Vec3 unwrapEyePosition(Entity entity, Operation<Vec3> original) {
		return level.getTransformer().SSO().Vector3D.unwrap(center, original.call(entity));
	}

	@WrapOperation(method = "hurtEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;position()Lnet/minecraft/world/phys/Vec3;"))
	public Vec3 unwrapPosition(Entity entity, Operation<Vec3> original) {
		return level.getTransformer().SSO().Vector3D.unwrap(center, original.call(entity));
	}
}
