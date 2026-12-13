/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.processing;

import com.fexl.circumnavigate.core.DimensionTransformer;
import com.fexl.circumnavigate.mixin.light.LayerLightSectionStorageAccessor;
import com.fexl.circumnavigate.mixin.light.LightEngineAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.lighting.LightEngine;

/**
 * Operations shared by the vanilla block and sky light engines. Light is only wrapped on the server.
 */
public final class WrappedLighting {
	private WrappedLighting() {
	}

	public static DimensionTransformer transformer(Object engine) {
		return ((LightEngineAccessor) engine).getChunkSource().getLevel() instanceof ServerLevel level ? level.getTransformer() : DimensionTransformer.DISABLED;
	}

	public static boolean isOver(Object engine, long blockPos) {
		DimensionTransformer transformer = transformer(engine);
		return transformer.Coord.X.isOver(BlockPos.getX(blockPos)) || transformer.Coord.Z.isOver(BlockPos.getZ(blockPos));
	}

	public static long wrap(Object engine, long blockPos) {
		return isOver(engine, blockPos) ? transformer(engine).Block.wrap(blockPos) : blockPos;
	}

	/**
	 * Chunks are lit once their direct neighbors are ready, which does not include those across the world bounds. Light which
	 * could not enter this chunk when they were lit is therefore collected once it is lit itself.
	 */
	public static void collectLightAcrossBounds(Object engine, ChunkPos chunkPos) {
		DimensionTransformer transformer = transformer(engine);
		if (!transformer.isWrapped() || transformer.Chunk.isOver(chunkPos)) {
			return;
		}

		LightEngineAccessor accessor = (LightEngineAccessor) engine;
		LayerLightSectionStorageAccessor storage = (LayerLightSectionStorageAccessor) accessor.circumnavigate$getStorage();
		LevelHeightAccessor height = accessor.getChunkSource().getLevel();

		for (Direction direction : Direction.Plane.HORIZONTAL) {
			ChunkPos neighbor = new ChunkPos(chunkPos.x() + direction.getStepX(), chunkPos.z() + direction.getStepZ());
			if (!transformer.Chunk.isOver(neighbor)) {
				continue;
			}
			neighbor = transformer.Chunk.wrap(neighbor);

			for (int sectionY = height.getMinSectionY() - 1; sectionY <= height.getMaxSectionY() + 1; sectionY++) {
				if (!storage.circumnavigate$storingLightForSection(SectionPos.asLong(neighbor.x(), sectionY, neighbor.z()))) {
					continue;
				}

				for (int side = 0; side < 16; side++) {
					// The column of the neighbor touching this chunk
					int x = neighbor.getMinBlockX() + (direction.getStepX() == 0 ? side : direction.getStepX() > 0 ? 0 : 15);
					int z = neighbor.getMinBlockZ() + (direction.getStepZ() == 0 ? side : direction.getStepZ() > 0 ? 0 : 15);

					for (int y = 0; y < 16; y++) {
						long pos = BlockPos.asLong(x, SectionPos.sectionToBlockCoord(sectionY, y), z);
						int level = storage.circumnavigate$getStoredLevel(pos);
						if (level > 1) {
							accessor.circumnavigate$enqueueIncrease(pos, LightEngine.QueueEntry.increaseOnlyOneDirection(level, false, direction.getOpposite()));
						}
					}
				}
			}
		}
	}
}
