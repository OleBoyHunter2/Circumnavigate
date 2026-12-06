/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.mixin.packet;

import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientboundAddEntityPacket.class)
public interface ClientboundAddEntityPacketAccessor {
	@Mutable @Accessor("x") void circumnavigate$setX(double x);

	@Mutable @Accessor("z") void circumnavigate$setZ(double z);
}
