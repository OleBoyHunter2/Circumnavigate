/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.compat;

import com.fexl.circumnavigate.core.DimensionTransformer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared state of the ScalableLux mixins.
 */
public final class ScalableLuxCompat {
	/** ScalableLux works on 5x5 chunk areas. Anything smaller would contain the same chunk twice. */
	private static final int AREA_WIDTH = 5;

	/** Transformers by light engine id, which is all the ScalableLux scheduler knows about the level. */
	private static final Map<Integer, DimensionTransformer> TRANSFORMERS = new ConcurrentHashMap<>();

	private ScalableLuxCompat() {
	}

	public static DimensionTransformer transformer(Level level) {
		if (level instanceof ServerLevel serverLevel) {
			DimensionTransformer transformer = serverLevel.getTransformer();
			if (transformer != null && transformer.isWrapped() && transformer.xWidth >= AREA_WIDTH && transformer.zWidth >= AREA_WIDTH) {
				return transformer;
			}
		}
		return DimensionTransformer.DISABLED;
	}

	public static void register(int engineId, Level level) {
		TRANSFORMERS.put(engineId, transformer(level));
	}

	public static DimensionTransformer transformer(int engineId) {
		return TRANSFORMERS.getOrDefault(engineId, DimensionTransformer.DISABLED);
	}
}
