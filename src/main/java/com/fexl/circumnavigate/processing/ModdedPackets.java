/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.processing;

import com.fexl.circumnavigate.core.DimensionTransformer;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Transforms the positions in packets of other mods. Their contents are unknown, but most of them are records and can be inspected.
 * <p>
 * Only positions close to the player are touched, and only where the client and the server disagree about them. That is never the
 * case for a player far from the world bounds who did not cross them.
 */
public final class ModdedPackets {
	private static final Logger LOGGER = LogUtils.getLogger();

	/** In blocks. Packets with a position are about something the player does or sees. */
	private static final int NEARBY = 256;

	/** Parts of the names of values which are no position in the world, e.g. those of blocks within a Create contraption. */
	private static final List<String> NO_POSITION = List.of("local", "offset", "relative", "motion", "velocity", "direction", "look", "normal", "size", "bounds");

	private static final ClassValue<Optional<Layout>> LAYOUTS = new ClassValue<>() {
		@Override
		protected Optional<Layout> computeValue(Class<?> type) {
			return Layout.of(type);
		}
	};

	private ModdedPackets() {
	}

	/**
	 * @param packet a packet or the payload of one
	 * @param toClient whether the server sends it
	 * @return a changed copy, or the same object if there is nothing to change
	 */
	@SuppressWarnings("unchecked")
	public static <T> T process(T packet, ServerPlayer player, boolean toClient) {
		Layout layout = LAYOUTS.get(packet.getClass()).orElse(null);
		return layout == null ? packet : (T) layout.process(packet, new Context(player, toClient));
	}

	private record Context(DimensionTransformer transformer, BlockPos client, boolean toClient) {
		private Context(ServerPlayer player, boolean toClient) {
			this(player.level().getTransformer(), player.getClientBlock(), toClient);
		}

		private BlockPos transform(BlockPos pos) {
			if (this.toClient) {
				if (this.transformer.Block.isOver(pos)) return pos;
				BlockPos transformed = this.transformer.Block.unwrap(this.client, pos);
				return this.isNearby(transformed) && !transformed.equals(pos) ? transformed : pos;
			}
			return this.transformer.Block.isOver(pos) && this.isNearby(pos) ? this.transformer.Block.wrap(pos) : pos;
		}

		/** Moved by whole worlds together with its block, so it does not lose any precision. */
		private Vec3 transform(Vec3 position) {
			BlockPos pos = BlockPos.containing(position);
			BlockPos transformed = this.transform(pos);
			return transformed == pos ? position : position.add(transformed.getX() - pos.getX(), 0, transformed.getZ() - pos.getZ());
		}

		private Object transform(Object value) {
			return switch (value) {
				case BlockPos pos -> this.transform(pos);
				case Vec3 position -> this.transform(position);
				case BlockHitResult hit -> {
					BlockPos pos = this.transform(hit.getBlockPos());
					yield pos == hit.getBlockPos() ? hit : new BlockHitResult(
						hit.getLocation().add(pos.getX() - hit.getBlockPos().getX(), 0, pos.getZ() - hit.getBlockPos().getZ()), hit.getDirection(), pos, hit.isInside()
					);
				}
				case null, default -> value;
			};
		}

		private boolean isNearby(BlockPos pos) {
			return Math.abs(pos.getX() - this.client.getX()) <= NEARBY && Math.abs(pos.getZ() - this.client.getZ()) <= NEARBY;
		}
	}

	/**
	 * @param positions the indices of all position objects
	 * @param x the index of a separate x coordinate, or -1
	 * @param z the index of a separate z coordinate, or -1
	 */
	private record Layout(Constructor<?> constructor, Method[] accessors, int[] positions, int x, int z) {
		private static Optional<Layout> of(Class<?> type) {
			String name = type.getName();
			if (!type.isRecord() || name.startsWith("net.minecraft.") || name.startsWith("net.fabricmc.") || name.startsWith("com.fexl.circumnavigate.")) {
				return Optional.empty();
			}

			try {
				RecordComponent[] components = type.getRecordComponents();
				int[] positions = new int[components.length];
				int count = 0;
				int x = -1;
				int z = -1;
				for (int i = 0; i < components.length; i++) {
					String component = components[i].getName().toLowerCase(Locale.ROOT);
					Class<?> componentType = components[i].getType();
					if (componentType == double.class) {
						if (component.equals("x")) x = i;
						if (component.equals("z")) z = i;
					}
					else if ((componentType == BlockPos.class || componentType == Vec3.class || componentType == BlockHitResult.class) && NO_POSITION.stream().noneMatch(component::contains)) {
						positions[count++] = i;
					}
				}
				if (count == 0 && (x < 0 || z < 0)) return Optional.empty();

				Constructor<?> constructor = type.getDeclaredConstructor(Stream.of(components).map(RecordComponent::getType).toArray(Class[]::new));
				constructor.setAccessible(true);
				Method[] accessors = Stream.of(components).map(RecordComponent::getAccessor).toArray(Method[]::new);
				for (Method accessor : accessors) accessor.setAccessible(true);
				return Optional.of(new Layout(constructor, accessors, Arrays.copyOf(positions, count), x, z));
			} catch (ReflectiveOperationException | RuntimeException e) {
				LOGGER.warn("Cannot transform the positions in {}", name, e);
				return Optional.empty();
			}
		}

		private Object process(Object packet, Context context) {
			try {
				Object[] values = new Object[this.accessors.length];
				for (int i = 0; i < values.length; i++) values[i] = this.accessors[i].invoke(packet);

				boolean changed = false;
				for (int index : this.positions) {
					Object transformed = context.transform(values[index]);
					changed |= transformed != values[index];
					values[index] = transformed;
				}
				if (this.x >= 0 && this.z >= 0) {
					Vec3 position = new Vec3((double) values[this.x], 0, (double) values[this.z]);
					Vec3 transformed = context.transform(position);
					changed |= transformed != position;
					values[this.x] = transformed.x;
					values[this.z] = transformed.z;
				}
				return changed ? this.constructor.newInstance(values) : packet;
			} catch (ReflectiveOperationException e) {
				LOGGER.error("Could not transform the positions in {}", packet.getClass().getName(), e);
				return packet;
			}
		}
	}
}
