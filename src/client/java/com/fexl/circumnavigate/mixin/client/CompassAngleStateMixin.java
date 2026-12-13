/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.mixin.client;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.item.properties.numeric.CompassAngleState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ItemOwner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Compasses point to the closest copy of their target.
 */
@Mixin(CompassAngleState.class)
public class CompassAngleStateMixin {
	@ModifyVariable(method = "getAngleFromEntityToPos", at = @At("HEAD"), argsOnly = true)
	private static BlockPos circumnavigate$unwrapTarget(BlockPos target, @Local(argsOnly = true) ItemOwner owner) {
		return owner.level().getTransformer().Block.unwrap(BlockPos.containing(owner.position()), target);
	}
}
