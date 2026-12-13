/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.mixin.client.debug;

import com.fexl.circumnavigate.Circumnavigate;
import com.fexl.circumnavigate.client.storage.DebugVariables;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Port of upstream's {@code KeyboardHandlerMixin}.
 * <p>
 * 26.3 still ships {@code handleChunkDebugKeys}, but only reaches it when {@code DEBUG_HOTKEYS} is enabled. As in
 * upstream, the chunk debug keys are made available whenever the mod runs in dev mode.
 * <p>
 * The F6 combinations toggle the renderers that 1.21.1 exposed as "discarded" debug keys:
 * <ul>
 *     <li>N: neighbour updates</li>
 *     <li>S: structure pieces</li>
 *     <li>P: pathfinding</li>
 *     <li>L: light levels</li>
 *     <li>C: chunk info</li>
 * </ul>
 */
@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
	/** GLFW key codes; the LWJGL classes are not on the compile classpath in 26.3. */
	private static final int CIRCUMNAVIGATE_KEY_F6 = 294;
	private static final int CIRCUMNAVIGATE_KEY_C = 67;
	private static final int CIRCUMNAVIGATE_KEY_L = 76;
	private static final int CIRCUMNAVIGATE_KEY_N = 78;
	private static final int CIRCUMNAVIGATE_KEY_P = 80;
	private static final int CIRCUMNAVIGATE_KEY_S = 83;

	@Shadow @Final private Minecraft minecraft;

	@Shadow private boolean handleChunkDebugKeys(KeyEvent event) {
		throw new AssertionError();
	}

	@Shadow private void debugFeedback(String message) {
		throw new AssertionError();
	}

	@Inject(method = "handleDebugKeys", at = @At("HEAD"), cancellable = true)
	private void circumnavigate$handleDebugKeys(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (!Circumnavigate.DEV_MODE) {
			return;
		}

		if (this.handleChunkDebugKeys(event)) {
			cir.setReturnValue(true);
		}
	}

	/**
	 * Makes "copy location" (F3 + C) copy the absolute position, matching what F3 displays.
	 */
	@WrapOperation(method = "handleDebugKeys", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getX()D"))
	private double circumnavigate$copyWrappedX(LocalPlayer player, Operation<Double> original) {
		return player.level().getTransformer().Coord.X.wrap(original.call(player).doubleValue());
	}

	@WrapOperation(method = "handleDebugKeys", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getZ()D"))
	private double circumnavigate$copyWrappedZ(LocalPlayer player, Operation<Double> original) {
		return player.level().getTransformer().Coord.Z.wrap(original.call(player).doubleValue());
	}

	@Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
	private void circumnavigate$keyPress(long windowPointer, int action, KeyEvent event, CallbackInfo ci) {
		if (!Circumnavigate.DEV_MODE) {
			return;
		}

		if (windowPointer != this.minecraft.getWindow().handle()) {
			return;
		}

		if (action == 0 || !InputConstants.isKeyDown(CIRCUMNAVIGATE_KEY_F6)) {
			return;
		}

		this.circumnavigate$handleMoreDebugKeys(event);
		this.minecraft.levelExtractor.debugRenderer.refreshRendererList();
		ci.cancel();
	}

	/**
	 * Handles the extra renderer toggles bound to F6. Mirrors upstream's {@code handleMoreDebugKeys}.
	 */
	@Unique
	private boolean circumnavigate$handleMoreDebugKeys(KeyEvent event) {
		switch (event.key()) {
			case CIRCUMNAVIGATE_KEY_N:
				DebugVariables.renderNeighborUpdates = !DebugVariables.renderNeighborUpdates;
				this.debugFeedback("NeighborUpdates: " + (DebugVariables.renderNeighborUpdates ? "shown" : "hidden"));
				break;
			case CIRCUMNAVIGATE_KEY_S:
				DebugVariables.renderStructurePieces = !DebugVariables.renderStructurePieces;
				this.debugFeedback("StructurePieces: " + (DebugVariables.renderStructurePieces ? "shown" : "hidden"));
				break;
			case CIRCUMNAVIGATE_KEY_P:
				DebugVariables.renderPathfinding = !DebugVariables.renderPathfinding;
				this.debugFeedback("PathFinding: " + (DebugVariables.renderPathfinding ? "shown" : "hidden"));
				break;
			case CIRCUMNAVIGATE_KEY_L:
				DebugVariables.renderLightDebug = !DebugVariables.renderLightDebug;
				this.debugFeedback("LightingLevels: " + (DebugVariables.renderLightDebug ? "shown" : "hidden"));
				break;
			case CIRCUMNAVIGATE_KEY_C:
				DebugVariables.renderChunkInfo = !DebugVariables.renderChunkInfo;
				this.debugFeedback("ChunkInfo: " + (DebugVariables.renderChunkInfo ? "shown" : "hidden"));
				break;
			default:
				return false;
		}
		return true;
	}
}
