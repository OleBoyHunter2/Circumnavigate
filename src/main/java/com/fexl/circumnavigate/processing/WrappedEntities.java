/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.processing;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

public final class WrappedEntities {
	private WrappedEntities() {
	}

	/**
	 * Runs an entity lookup on both sides of the world bounds if the area reaches over them.
	 */
	public static List<Entity> get(Level level, AABB area, Function<AABB, List<Entity>> lookup) {
		List<AABB> boxes = level.getTransformer().SSO().AABoundingBox.splitAcrossBounds(area);
		if (boxes.size() == 1) {
			return lookup.apply(boxes.getFirst());
		}

		// An entity right at the bounds can be found on both sides
		Set<Entity> entities = new LinkedHashSet<>();
		for (AABB box : boxes) {
			entities.addAll(lookup.apply(box));
		}
		return new ArrayList<>(entities);
	}
}
