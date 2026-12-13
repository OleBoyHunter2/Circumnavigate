/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.client.gui.debug;

import com.fexl.circumnavigate.core.DimensionTransformer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

/**
 * 26.3 counterpart of upstream's {@code DebugScreenOverlayMixin}.
 * <p>
 * 1.21.1 built its F3 text inside {@code DebugScreenOverlay#getGameInformation}, so upstream appended a few
 * lines to that list. 26.3 turned the F3 text into a list of independently toggleable {@link DebugScreenEntry
 * debug entries}, so the same information is exposed as a real entry instead - it is part of the default
 * profile, which makes it appear in the overlay exactly like upstream, while also being toggleable.
 */
public class WrappingDebugEntry implements DebugScreenEntry {
	public void display(DebugScreenDisplayer displayer, @Nullable Level serverOrClientLevel, @Nullable LevelChunk clientChunk, @Nullable LevelChunk serverChunk) {
		Minecraft minecraft = Minecraft.getInstance();
		Level level = serverOrClientLevel != null ? serverOrClientLevel : minecraft.level;
		if (level == null) {
			return;
		}

		DimensionTransformer transformer = level.getTransformer();
		if (transformer == null || !transformer.isWrapped()) {
			return;
		}

		Entity entity = minecraft.getCameraEntity();
		if (entity != null) {
			BlockPos blockPos = entity.blockPosition();
			ChunkPos chunkPos = ChunkPos.containing(blockPos);

			// The position entry shows the absolute position, so show the continuous client-side one once they differ
			if (transformer.Coord.X.isOver(blockPos.getX()) || transformer.Coord.Z.isOver(blockPos.getZ())) {
				displayer.addLine(String.format(
					Locale.ROOT,
					"Client Block: %d %d %d",
					blockPos.getX(),
					blockPos.getY(),
					blockPos.getZ()
				));
				displayer.addLine(String.format(
					Locale.ROOT,
					"Client Chunk: %d %d %d",
					chunkPos.x(),
					SectionPos.blockToSectionCoord(blockPos.getY()),
					chunkPos.z()
				));
			}
		}

		// Shows the wrapping info
		displayer.addLine(transformer.toString());
	}
}
