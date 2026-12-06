/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.processing;

import com.fexl.circumnavigate.core.DimensionTransformer;
import com.fexl.circumnavigate.mixin.packet.ClientboundAddEntityPacketAccessor;
import com.fexl.circumnavigate.mixin.packet.TrackedWaypointChunkAccessor;
import com.fexl.circumnavigate.mixin.packet.TrackedWaypointPositionAccessor;
import com.fexl.circumnavigate.storage.TransformerRequests;
import com.mojang.logging.LogUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.PositionAndRotation;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.VibrationParticleOption;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.PacketListener;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.*;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.PositionPath;
import net.minecraft.world.entity.PositionStep;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.vehicle.minecart.NewMinecartBehavior;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.gameevent.BlockPositionSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.waypoints.TrackedWaypoint;
import org.slf4j.Logger;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.*;

/**
 * Transforms packets into their wrapped counterparts.
 */
@SuppressWarnings({"unused", "unchecked"})
public class PacketTransformer {
	private static final Map<Class<? extends Packet<?>>, Method> methodCache = new HashMap<>();

	static Logger LOGGER = LogUtils.getLogger();

	//Optimization to cache reflection requests.
	static {
		Method[] methods = PacketTransformer.class.getDeclaredMethods();

		for(Method method : methods) {
			if(method.getName().equals("transformPacket")) {
				Class<?>[] parameters = method.getParameterTypes();
				if(parameters.length == 2) {
					if(Packet.class.isAssignableFrom(parameters[0]) && parameters[1] == ServerPlayer.class) {
						PacketTransformer.methodCache.put((Class<? extends Packet<?>>) parameters[0], method);
					}
				}
			}
		}
	}

	/**
	 * Uses reflection to determine which packet goes to which transformPacket method.
	 */
	public static <T extends PacketListener> Packet<T> process(Packet<T> packet, ServerPlayer player, boolean toClient) {
		Method transformedPacket = methodCache.get(packet.getClass());

		//A method does not exist to handle the packet. It is either of no interest or from another mod
		if(transformedPacket == null) {
			return (Packet<T>) processModded(packet, player, toClient);
		}
		try {
			//Process the packet with its transformer method. TODO find a way to automatically register all the overrided transformPacket methods without the use of reflection. Reflection invoking is slow.
			return (Packet<T>) transformedPacket.invoke(PacketTransformer.class, packet, player);
		//This should never occur.
		} catch (InvocationTargetException | IllegalAccessException e) {
			LOGGER.error("{} couldn't be processed by the transformer!", packet.getClass().getSimpleName());
			return packet;
		}
	}

	private static Packet<?> processModded(Packet<?> packet, ServerPlayer player, boolean toClient) {
		//Mods extend this packet to send more data along, so it cannot be replaced
		if(packet instanceof ClientboundAddEntityPacket addEntityPacket) {
			ClientboundAddEntityPacketAccessor accessor = (ClientboundAddEntityPacketAccessor) addEntityPacket;
			accessor.circumnavigate$setX(getClientX(player, getServerX(player, addEntityPacket.getX())));
			accessor.circumnavigate$setZ(getClientZ(player, getServerZ(player, addEntityPacket.getZ())));
			return packet;
		}
		if(packet instanceof ClientboundCustomPayloadPacket(CustomPacketPayload payload)) {
			CustomPacketPayload newPayload = ModdedPackets.process(payload, player, toClient);
			return newPayload == payload ? packet : new ClientboundCustomPayloadPacket(newPayload);
		}
		if(packet instanceof ServerboundCustomPayloadPacket(CustomPacketPayload payload)) {
			CustomPacketPayload newPayload = ModdedPackets.process(payload, player, toClient);
			return newPayload == payload ? packet : new ServerboundCustomPayloadPacket(newPayload);
		}
		return ModdedPackets.process(packet, player, toClient);
	}

	@FunctionalInterface
	private interface BufferFiller<T> {
		void fill(T buffer);
	}

	private static <B extends ByteBuf, T> T newBuffer(StreamCodec<B, T> codec, BufferFiller<B> filler) {
		B buffer = (B) new RegistryFriendlyByteBuf(Unpooled.buffer(), TransformerRequests.server.registryAccess());
		filler.fill(buffer);
		return codec.decode(buffer);
	}

	private static DimensionTransformer playerTransformer(ServerPlayer serverPlayer) {
		return serverPlayer.level().getTransformer();
	}

	private static double getClientX(ServerPlayer player, double packetX) {
		return playerTransformer(player).Coord.X.unwrap(player.getClientX(), packetX);
	}

	private static double getServerX(ServerPlayer player, double packetX) {
		return playerTransformer(player).Coord.X.wrap(packetX);
	}

	private static double getClientZ(ServerPlayer player, double packetZ) {
		return playerTransformer(player).Coord.Z.unwrap(player.getClientZ(), packetZ);
	}

	private static double getServerZ(ServerPlayer player, double packetZ) {
		return playerTransformer(player).Coord.Z.wrap(packetZ);
	}

	private static int getClientX(ServerPlayer player, int packetX) {
		return playerTransformer(player).Coord.X.unwrap(player.getClientBlock().getX(), packetX);
	}

	private static int getServerX(ServerPlayer player, int packetX) {
		return playerTransformer(player).Coord.X.wrap(packetX);
	}

	private static int getClientZ(ServerPlayer player, int packetZ) {
		return playerTransformer(player).Coord.Z.unwrap(player.getClientBlock().getZ(), packetZ);
	}

	private static int getServerZ(ServerPlayer player, int packetZ) {
		return playerTransformer(player).Coord.Z.wrap(packetZ);
	}

	private static ChunkPos getClientChunkPos(ServerPlayer player, ChunkPos packetChunkPos) {
		return playerTransformer(player).Chunk.unwrap(player.getClientChunk(), packetChunkPos);
	}

	private static BlockPos getClientBlockPos(ServerPlayer player, BlockPos packetBlockPos) {
		return playerTransformer(player).Block.unwrap(player.getClientBlock(), packetBlockPos);
	}

	private static BlockPos getServerBlockPos(ServerPlayer player, BlockPos packetBlockPos) {
		return playerTransformer(player).Block.wrap(packetBlockPos);
	}

	private static Vec3 getClientVec3(ServerPlayer player, Vec3 packetVec3) {
		return playerTransformer(player).Vector3D.unwrap(player.getClientPosition(), packetVec3);
	}

	private static Vec3 getServerVec3(ServerPlayer player, Vec3 packetVec3) {
		return playerTransformer(player).Vector3D.wrap(packetVec3);
	}

	/**
	 * Relative coordinates are offsets instead of positions, so they are left alone.
	 */
	private static PositionMoveRotation getClientChange(ServerPlayer player, PositionMoveRotation change, Set<Relative> relatives) {
		double x = relatives.contains(Relative.X) ? change.position().x : getClientX(player, change.position().x);
		double z = relatives.contains(Relative.Z) ? change.position().z : getClientZ(player, change.position().z);

		return new PositionMoveRotation(new Vec3(x, change.position().y, z), change.deltaMovement(), change.yRot(), change.xRot());
	}

	private static AABB getClientAABB(ServerPlayer player, AABB packetAABB) {
		return playerTransformer(player).AABoundingBox.unwrap(new AABB(player.getClientBlock()), packetAABB);
	}

	private static BoundingBox getClientBB(ServerPlayer player, BoundingBox packetBB) {
		return playerTransformer(player).BoundingBox.unwrap(new AABB(player.getClientBlock()), AABB.of(packetBB));
	}

	private static int getLimitedDistance(ServerPlayer player, int distance) {
		return playerTransformer(player).limitViewDistance(distance);
	}

	private static ServerboundPlayerActionPacket transformPacket(ServerboundPlayerActionPacket packet, ServerPlayer player) {
		return new ServerboundPlayerActionPacket(packet.getAction(), getServerBlockPos(player, packet.getPos()), packet.getDirection(), packet.getSequence());
	}

	private static ServerboundBlockEntityTagQueryPacket transformPacket(ServerboundBlockEntityTagQueryPacket packet, ServerPlayer player) {
		return new ServerboundBlockEntityTagQueryPacket(packet.getTransactionId(), getServerBlockPos(player, packet.getPos()));
	}

	private static ServerboundInteractPacket transformPacket(ServerboundInteractPacket packet, ServerPlayer player) {
		return new ServerboundInteractPacket(packet.entityId(), packet.hand(), getServerVec3(player, packet.location()), packet.usingSecondaryAction());
	}

	/**
	 * Until the client confirms a teleport, its movements are still those from before it. The server ignores them as well.
	 */
	private static void setMovedClientPosition(ServerPlayer player, double x, double z) {
		if(player.connection.awaitingPositionFromClient != null) return;

		player.setClientX(x);
		player.setClientZ(z);
	}

	private static ServerboundMovePlayerPacket.Pos transformPacket(ServerboundMovePlayerPacket.Pos packet, ServerPlayer player) {
		setMovedClientPosition(player, packet.getX(0), packet.getZ(0));

		return new ServerboundMovePlayerPacket.Pos(getServerX(player, packet.getX(0)), packet.getY(0), getServerZ(player, packet.getZ(0)), packet.isOnGround(), packet.horizontalCollision());
	}

	private static ServerboundMovePlayerPacket.PosRot transformPacket(ServerboundMovePlayerPacket.PosRot packet, ServerPlayer player) {
		setMovedClientPosition(player, packet.getX(0), packet.getZ(0));

		return new ServerboundMovePlayerPacket.PosRot(getServerX(player, packet.getX(0)), packet.getY(0), getServerZ(player, packet.getZ(0)), packet.getYRot(0), packet.getXRot(0), packet.isOnGround(), packet.horizontalCollision());
	}

	/**
	 * 26.3 has the client confirm teleports with its position, which is then handled like any other movement.
	 */
	private static ServerboundAcceptTeleportationPacket transformPacket(ServerboundAcceptTeleportationPacket packet, ServerPlayer player) {
		player.setClientX(packet.x());
		player.setClientZ(packet.z());

		return new ServerboundAcceptTeleportationPacket(packet.id(), getServerX(player, packet.x()), packet.y(), getServerZ(player, packet.z()), packet.yRot(), packet.xRot());
	}

	private static ServerboundPickItemFromBlockPacket transformPacket(ServerboundPickItemFromBlockPacket packet, ServerPlayer player) {
		return new ServerboundPickItemFromBlockPacket(getServerBlockPos(player, packet.pos()), packet.includeData());
	}

	private static ServerboundSetTestBlockPacket transformPacket(ServerboundSetTestBlockPacket packet, ServerPlayer player) {
		return new ServerboundSetTestBlockPacket(getServerBlockPos(player, packet.position()), packet.mode(), packet.message());
	}

	private static ServerboundTestInstanceBlockActionPacket transformPacket(ServerboundTestInstanceBlockActionPacket packet, ServerPlayer player) {
		return new ServerboundTestInstanceBlockActionPacket(getServerBlockPos(player, packet.pos()), packet.action(), packet.data());
	}

	private static ServerboundMoveVehiclePacket transformPacket(ServerboundMoveVehiclePacket packet, ServerPlayer player) {
		PositionAndRotation movingTo = packet.movingTo();
		return new ServerboundMoveVehiclePacket(PositionAndRotation.of(getServerVec3(player, movingTo.position()), movingTo.yRot(), movingTo.xRot()), packet.onGround());
	}

	private static ServerboundJigsawGeneratePacket transformPacket(ServerboundJigsawGeneratePacket packet, ServerPlayer player) {
		return new ServerboundJigsawGeneratePacket(getServerBlockPos(player, packet.getPos()), packet.levels(), packet.keepJigsaws());
	}

	private static ServerboundSetCommandBlockPacket transformPacket(ServerboundSetCommandBlockPacket packet, ServerPlayer player) {
		return new ServerboundSetCommandBlockPacket(getServerBlockPos(player, packet.getPos()), packet.getCommand(), packet.getMode(), packet.isTrackOutput(), packet.isConditional(), packet.isAutomatic());
	}

	private static ServerboundSetJigsawBlockPacket transformPacket(ServerboundSetJigsawBlockPacket packet, ServerPlayer player) {
		return new ServerboundSetJigsawBlockPacket(getServerBlockPos(player, packet.getPos()), packet.getName(), packet.getTarget(), packet.getPool(), packet.getFinalState(), packet.getJoint(), packet.getSelectionPriority(), packet.getPlacementPriority());
	}

	private static ServerboundSetStructureBlockPacket transformPacket(ServerboundSetStructureBlockPacket packet, ServerPlayer player) {
		return new ServerboundSetStructureBlockPacket(getServerBlockPos(player, packet.getPos()), packet.getUpdateType(), packet.getMode(), packet.getName(), packet.getOffset(), packet.getSize(), packet.getMirror(), packet.getRotation(), packet.getData(), packet.isIgnoreEntities(), packet.isStrict(), packet.isShowAir(), packet.isShowBoundingBox(), packet.getIntegrity(), packet.getSeed());
	}

	private static ServerboundSignUpdatePacket transformPacket(ServerboundSignUpdatePacket packet, ServerPlayer player) {
		return new ServerboundSignUpdatePacket(getServerBlockPos(player, packet.pos()), packet.lines(), packet.slot());
	}

	private static ServerboundUseItemOnPacket transformPacket(ServerboundUseItemOnPacket packet, ServerPlayer player) {
		BlockHitResult oldBlockHit = packet.hitResult();
		BlockHitResult newBlockHit = new BlockHitResult(getServerVec3(player, oldBlockHit.getLocation()), oldBlockHit.getDirection(), getServerBlockPos(player, oldBlockHit.getBlockPos()), oldBlockHit.isInside());
		return new ServerboundUseItemOnPacket(packet.hand(), newBlockHit, packet.sequence());
	}

	private static ClientboundLoginPacket transformPacket(ClientboundLoginPacket packet, ServerPlayer player) {
		return new ClientboundLoginPacket(packet.playerId(), packet.hardcore(), packet.levels(), packet.maxPlayers(), getLimitedDistance(player, packet.chunkRadius()), getLimitedDistance(player, packet.simulationDistance()), packet.reducedDebugInfo(), packet.showDeathScreen(), packet.doLimitedCrafting(), packet.commonPlayerSpawnInfo(), packet.onlineMode(), packet.enforcesSecureChat());
	}

	private static ClientboundSetChunkCacheRadiusPacket transformPacket(ClientboundSetChunkCacheRadiusPacket packet, ServerPlayer player) {
		return new ClientboundSetChunkCacheRadiusPacket(getLimitedDistance(player, packet.getRadius()));
	}

	private static ClientboundSetSimulationDistancePacket transformPacket(ClientboundSetSimulationDistancePacket packet, ServerPlayer player) {
		return new ClientboundSetSimulationDistancePacket(getLimitedDistance(player, packet.simulationDistance()));
	}

	private static ClientboundSetChunkCacheCenterPacket transformPacket(ClientboundSetChunkCacheCenterPacket packet, ServerPlayer player) {
		ChunkPos newPos = getClientChunkPos(player, new ChunkPos(packet.getX(), packet.getZ()));
		return new ClientboundSetChunkCacheCenterPacket(newPos.x(), newPos.z());
	}

	private static ClientboundLightUpdatePacket transformPacket(ClientboundLightUpdatePacket packet, ServerPlayer player) {
		ChunkPos newPos = getClientChunkPos(player, new ChunkPos(packet.x(), packet.z()));
		return new ClientboundLightUpdatePacket(newPos.x(), newPos.z(), packet.lightData());
	}

	private static ClientboundLevelChunkWithLightPacket transformPacket(ClientboundLevelChunkWithLightPacket packet, ServerPlayer player) {
		ChunkPos newPos = getClientChunkPos(player, new ChunkPos(packet.x(), packet.z()));
		return new ClientboundLevelChunkWithLightPacket(newPos.x(), newPos.z(), packet.chunkData(), packet.lightData());
	}

	private static ClientboundDamageEventPacket transformPacket(ClientboundDamageEventPacket packet, ServerPlayer player) {
		Optional<Vec3> oldPos = packet.sourcePosition();
		Optional<Vec3> newPos = Optional.empty();
		if(oldPos.isPresent()) {
			newPos = Optional.of(getClientVec3(player, oldPos.get()));
		}
		return new ClientboundDamageEventPacket(packet.entityId(), packet.sourceType(), packet.sourceCauseId(), packet.sourceDirectId(), newPos);
	}

	private static ClientboundChunksBiomesPacket transformPacket(ClientboundChunksBiomesPacket packet, ServerPlayer player) {
		List<ClientboundChunksBiomesPacket.ChunkBiomeData> newData = new ArrayList<>();

		packet.chunkBiomeData().forEach(chunkBiomeData -> {
			newData.add(new ClientboundChunksBiomesPacket.ChunkBiomeData(getClientChunkPos(player, chunkBiomeData.pos()), chunkBiomeData.buffer()));
		});

		return new ClientboundChunksBiomesPacket(newData);
	}

	private static ClientboundSoundPacket transformPacket(ClientboundSoundPacket packet, ServerPlayer player) {
		return new ClientboundSoundPacket(packet.getSound(), packet.getSource(), getClientX(player, packet.getX()), packet.getY(), getClientZ(player, packet.getZ()), packet.getVolume(), packet.getPitch(), packet.getSeed());
	}

	private static ClientboundExplodePacket transformPacket(ClientboundExplodePacket packet, ServerPlayer player) {
		Vec3 center = packet.center();
		return new ClientboundExplodePacket(getClientVec3(player, center), packet.radius(), packet.blockCount(), packet.playerKnockback(), packet.explosionParticle(), packet.explosionSound(), packet.blockParticles(), packet.playSound());
	}

	private static ClientboundLevelParticlesPacket transformPacket(ClientboundLevelParticlesPacket packet, ServerPlayer player) {
		ParticleOptions options = packet.particle();

		//This particle is the only known one which uses a position.
		if(options instanceof VibrationParticleOption particleOption) {
			Optional<Vec3> position = particleOption.getDestination().getPosition(player.level());
			Optional<Vec3> newPosition = Optional.empty();
			if(position.isPresent()) newPosition = Optional.of(getClientVec3(player, position.get()));
			if(newPosition.isPresent()) options = new VibrationParticleOption(new BlockPositionSource(new BlockPos(Mth.floor(newPosition.get().x), Mth.floor(newPosition.get().y), Mth.floor(newPosition.get().z))), particleOption.getArrivalInTicks());
		}

		return new ClientboundLevelParticlesPacket(options, packet.overrideLimiter(), packet.alwaysShow(), getClientX(player, packet.x()), packet.y(), getClientZ(player, packet.z()), packet.xDist(), packet.yDist(), packet.zDist(), packet.xMaxSpeed(), packet.yMaxSpeed(), packet.zMaxSpeed(), packet.count(), packet.randomizationType());
	}

	private static ClientboundOpenSignEditorPacket transformPacket(ClientboundOpenSignEditorPacket packet, ServerPlayer player) {
		return new ClientboundOpenSignEditorPacket(getClientBlockPos(player, packet.pos()), packet.slot());
	}

	private static ClientboundBlockEventPacket transformPacket(ClientboundBlockEventPacket packet, ServerPlayer player) {
		return new ClientboundBlockEventPacket(getClientBlockPos(player, packet.getPos()), packet.getBlock(), packet.getB0(), packet.getB1());
	}

	private static ClientboundForgetLevelChunkPacket transformPacket(ClientboundForgetLevelChunkPacket packet, ServerPlayer player) {
		return new ClientboundForgetLevelChunkPacket(getClientChunkPos(player, packet.pos()));
	}

	private static ClientboundBlockUpdatePacket transformPacket(ClientboundBlockUpdatePacket packet, ServerPlayer player) {
		return new ClientboundBlockUpdatePacket(getClientBlockPos(player, packet.getPos()), packet.getBlockState());
	}

	private static ClientboundBlockDestructionPacket transformPacket(ClientboundBlockDestructionPacket packet, ServerPlayer player) {
		return new ClientboundBlockDestructionPacket(packet.getId(), getClientBlockPos(player, packet.getPos()), packet.getProgress());
	}

	private static ClientboundSectionBlocksUpdatePacket transformPacket(ClientboundSectionBlocksUpdatePacket packet, ServerPlayer player) {
		//Translate the SectionPos relative to the player
		SectionPos originalSectionPos = packet.sectionPos;
		ChunkPos playerChunk = getClientChunkPos(player, originalSectionPos.chunk());
		SectionPos newPos = SectionPos.of(playerChunk, originalSectionPos.y());

		return newBuffer(ClientboundSectionBlocksUpdatePacket.STREAM_CODEC, buffer -> {
			buffer.writeLong(newPos.asLong());
			buffer.writeVarInt(packet.positions.length);

			for (int i = 0; i < packet.positions.length; i++) {
				buffer.writeVarLong((long)Block.getId(packet.states[i]) << 12 | (long)packet.positions[i]);
			}
		});
	}

	private static ClientboundPlayerLookAtPacket transformPacket(ClientboundPlayerLookAtPacket packet, ServerPlayer player) {
		return newBuffer(ClientboundPlayerLookAtPacket.STREAM_CODEC, buffer -> {
			buffer.writeEnum(packet.getFromAnchor());
			buffer.writeDouble(getClientX(player, packet.x));
			buffer.writeDouble(packet.y);
			buffer.writeDouble(getClientZ(player, packet.z));
			buffer.writeBoolean(packet.atEntity);
			if (packet.atEntity) {
				buffer.writeVarInt(packet.entity);
				buffer.writeEnum(packet.toAnchor);
			}
		});
	}

	private static ClientboundLevelEventPacket transformPacket(ClientboundLevelEventPacket packet, ServerPlayer player) {
		return new ClientboundLevelEventPacket(packet.getType(), getClientBlockPos(player, packet.getPos()), packet.getData(), packet.isGlobalEvent());
	}

	private static ClientboundPlayerPositionPacket transformPacket(ClientboundPlayerPositionPacket packet, ServerPlayer player) {
		Set<Relative> relatives = packet.relatives();
		PositionMoveRotation change = getClientChange(player, packet.change(), relatives);

		//The client is there by the time it receives anything sent after this, like the chunks around its new position
		player.setClientX(change.position().x + (relatives.contains(Relative.X) ? player.getClientX() : 0));
		player.setClientZ(change.position().z + (relatives.contains(Relative.Z) ? player.getClientZ() : 0));

		return new ClientboundPlayerPositionPacket(packet.id(), change, relatives);
	}

	private static ClientboundBlockEntityDataPacket transformPacket(ClientboundBlockEntityDataPacket packet, ServerPlayer player) {
		return newBuffer(ClientboundBlockEntityDataPacket.STREAM_CODEC, buffer -> {
			buffer.writeBlockPos(getClientBlockPos(player, packet.getPos()));
			ByteBufCodecs.registry(net.minecraft.core.registries.Registries.BLOCK_ENTITY_TYPE).encode(buffer, packet.getType());
			buffer.writeNbt(packet.getTag());
		});
	}

	private static ClientboundSetEntityDataPacket transformPacket(ClientboundSetEntityDataPacket packet, ServerPlayer player) {
		List<SynchedEntityData.DataValue<?>> repackedItems = new ArrayList<>();

		for (SynchedEntityData.DataValue<?> dataValue : packet.packedItems()) {
			if(dataValue.serializer().equals(EntityDataSerializers.BLOCK_POS)) {
				BlockPos newBlockPos = getClientBlockPos(player, (BlockPos) dataValue.value());
				SynchedEntityData.DataValue<BlockPos> newValue = new SynchedEntityData.DataValue<>(dataValue.id(), EntityDataSerializers.BLOCK_POS, newBlockPos);
				repackedItems.add(newValue);
			}
			else if(dataValue.serializer().equals(EntityDataSerializers.OPTIONAL_BLOCK_POS)) {
				Optional<BlockPos> value = (Optional<BlockPos>) dataValue.value();
				Optional<BlockPos> newBlockPos = Optional.empty();
				if(value.isPresent()) newBlockPos = Optional.of(getClientBlockPos(player, value.get()));

				SynchedEntityData.DataValue<Optional<BlockPos>> newValue = new SynchedEntityData.DataValue<>(dataValue.id(), EntityDataSerializers.OPTIONAL_BLOCK_POS, newBlockPos);
				repackedItems.add(newValue);
			}
			else if(dataValue.serializer().equals(EntityDataSerializers.OPTIONAL_GLOBAL_POS)) {
				Optional<GlobalPos> value = (Optional<GlobalPos>) dataValue.value();
				Optional<GlobalPos> newGlobalPos = Optional.empty();
				if(value.isPresent()) newGlobalPos = Optional.of(new GlobalPos(value.get().dimension(), getClientBlockPos(player, value.get().pos())));

				SynchedEntityData.DataValue<Optional<GlobalPos>> newValue = new SynchedEntityData.DataValue<>(dataValue.id(), EntityDataSerializers.OPTIONAL_GLOBAL_POS, newGlobalPos);
				repackedItems.add(newValue);
			}
			else {
				repackedItems.add(dataValue);
			}
		}

		return new ClientboundSetEntityDataPacket(packet.id(), repackedItems);
	}

	private static ClientboundAddEntityPacket transformPacket(ClientboundAddEntityPacket packet, ServerPlayer player) {
		return new ClientboundAddEntityPacket(
			packet.getId(),
			packet.getUUID(),
			getClientX(player, packet.getX()),
			packet.getY(),
			getClientZ(player, packet.getZ()),
			packet.getXRot(),
			packet.getYRot(),
			packet.getType(),
			packet.getData(),
			packet.getMovement(),
			packet.getYHeadRot()
		);
	}

	/**
	 * Sent instead of a relative move when an entity lands, crosses the world bounds, moves fast, or has not been synced for a while.
	 */
	private static ClientboundEntityPositionSyncPacket transformPacket(ClientboundEntityPositionSyncPacket packet, ServerPlayer player) {
		PositionPath path;
		if(packet.position() instanceof PositionPath.Stepped stepped) {
			path = PositionPath.stepped(stepped.steps().stream().map(step -> new PositionStep(getClientVec3(player, step.position()), step.tickOffset())).toList());
		}
		else {
			path = PositionPath.of(getClientVec3(player, packet.position().endPosition()));
		}
		return new ClientboundEntityPositionSyncPacket(packet.id(), path, packet.yRot(), packet.xRot(), packet.onGround());
	}

	private static ClientboundMoveMinecartPacket transformPacket(ClientboundMoveMinecartPacket packet, ServerPlayer player) {
		return new ClientboundMoveMinecartPacket(packet.entityId(), packet.lerpSteps().stream()
			.map(step -> new NewMinecartBehavior.MinecartStep(getClientVec3(player, step.position()), step.movement(), step.yRot(), step.xRot(), step.weight()))
			.toList());
	}

	private static ClientboundAddTransientBlockPacket transformPacket(ClientboundAddTransientBlockPacket packet, ServerPlayer player) {
		return new ClientboundAddTransientBlockPacket(getClientBlockPos(player, packet.getPos()), packet.getBlockState());
	}

	private static ClientboundGameTestHighlightPosPacket transformPacket(ClientboundGameTestHighlightPosPacket packet, ServerPlayer player) {
		return new ClientboundGameTestHighlightPosPacket(getClientBlockPos(player, packet.absolutePos()), packet.relativePos());
	}

	private static ClientboundTrackedWaypointPacket transformPacket(ClientboundTrackedWaypointPacket packet, ServerPlayer player) {
		TrackedWaypoint waypoint = packet.waypoint();
		UUID id = waypoint.id().left().orElse(null);
		if(id == null) return packet;

		if((Object) waypoint instanceof TrackedWaypointPositionAccessor accessor) {
			Vec3i position = accessor.circumnavigate$getPosition();
			waypoint = TrackedWaypoint.setPosition(id, waypoint.icon(), getClientBlockPos(player, new BlockPos(position.getX(), position.getY(), position.getZ())));
		}
		else if((Object) waypoint instanceof TrackedWaypointChunkAccessor accessor) {
			waypoint = TrackedWaypoint.setChunk(id, waypoint.icon(), getClientChunkPos(player, accessor.circumnavigate$getChunk()));
		}
		return new ClientboundTrackedWaypointPacket(packet.operation(), waypoint);
	}

	private static ClientboundMoveVehiclePacket transformPacket(ClientboundMoveVehiclePacket packet, ServerPlayer player) {
		PositionAndRotation movingTo = packet.movingTo();
		return new ClientboundMoveVehiclePacket(PositionAndRotation.of(getClientVec3(player, movingTo.position()), movingTo.yRot(), movingTo.xRot()));
	}

	private static ClientboundTeleportEntityPacket transformPacket(ClientboundTeleportEntityPacket packet, ServerPlayer player) {
		return new ClientboundTeleportEntityPacket(packet.id(), getClientChange(player, packet.change(), packet.relatives()), packet.relatives(), packet.onGround());
	}

	private static ClientboundBundlePacket transformPacket(ClientboundBundlePacket packet, ServerPlayer player) {
		List<Packet<? super ClientGamePacketListener>> outputPackets = new ArrayList<>();
		packet.subPackets().forEach((subPacket) -> {
			outputPackets.add(PacketTransformer.process(subPacket, player, true));
		});

		return new ClientboundBundlePacket(outputPackets);
	}
}
