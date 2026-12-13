/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.compat.mixin.scalablelux;

import com.fexl.circumnavigate.compat.ScalableLuxCompat;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "ca.spottedleaf.starlight.common.light.StarLightInterface", remap = false)
public class StarLightInterfaceMixin {
	@Shadow @Final protected Level world;
	@Shadow @Final private int instanceId;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void circumnavigate$registerTransformer(CallbackInfo ci) {
		ScalableLuxCompat.register(this.instanceId, this.world);
	}
}
