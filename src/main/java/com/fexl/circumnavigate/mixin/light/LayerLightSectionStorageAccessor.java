/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.mixin.light;

import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LayerLightSectionStorage.class)
public interface LayerLightSectionStorageAccessor {
	@Invoker("storingLightForSection")
	boolean circumnavigate$storingLightForSection(long sectionPos);

	@Invoker("getStoredLevel")
	int circumnavigate$getStoredLevel(long blockPos);
}
