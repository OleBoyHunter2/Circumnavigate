/*
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.fexl.circumnavigate.mixin.entity.collisions;

import com.fexl.circumnavigate.core.DimensionTransformer;
import com.google.common.collect.AbstractIterator;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Cursor3D;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockCollisions;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BiFunction;

@Mixin(BlockCollisions.class)
public abstract class BlockCollisionsMixin<T> extends AbstractIterator<T> {
	@Unique
	ServerLevel serverLevel;

	@Mutable @Shadow @Final private AABB box;
	@Mutable @Shadow @Final private Cursor3D cursor;
	@Mutable @Shadow @Final private VoxelShape entityShape;

	/**
	 * Every constructor delegates to this one, including {@code getBlockCollisionsFromContext}, which is what
	 * movement and the server's move checks use. Keeps box, shape, and cursor in the entity's frame.
	 */
	@Inject(method = "<init>(Lnet/minecraft/world/level/CollisionGetter;Lnet/minecraft/world/phys/shapes/CollisionContext;Lnet/minecraft/world/phys/AABB;ZLjava/util/function/BiFunction;)V", at = @At("RETURN"))
	private void wrap3DCursor(CollisionGetter collisionGetter, CollisionContext context, AABB box, boolean onlySuffocatingBlocks, BiFunction<BlockPos.MutableBlockPos, VoxelShape, T> resultProvider, CallbackInfo ci) {
		this.serverLevel = null;
		// Only apply wrapped collision logic on the server.
		if (!(collisionGetter instanceof ServerLevel level) || !level.getTransformer().isWrapped()) return;
		this.serverLevel = level;

		Entity entity = context instanceof EntityCollisionContext entityContext ? entityContext.getEntity() : null;
		if (entity == null) return;

		// Unwrap against the entity frame.
		AABB adjustedBox = level.getTransformer().AABoundingBox.unwrap(entity.getBoundingBox(), box);
		if (!isSameBox(adjustedBox, box)) {
			this.box = adjustedBox;
			this.entityShape = Shapes.create(adjustedBox);
			this.cursor = createCursor(adjustedBox);
		}
	}

	/**
	 * Reads blocks past the bounds from the wrapped chunk, never from stale chunks stored past the bounds.
	 */
	@WrapOperation(method = "computeNext", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/BlockCollisions;getChunk(II)Lnet/minecraft/world/level/BlockGetter;"))
	public BlockGetter getChunk(BlockCollisions<?> instance, int x, int z, Operation<BlockGetter> original) {
		if (this.serverLevel == null) return original.call(instance, x, z);
		DimensionTransformer transformer = this.serverLevel.getTransformer();
		return original.call(instance, transformer.Coord.X.wrap(x), transformer.Coord.Z.wrap(z));
	}

	/*
	 * Block lookups use the wrapped position, while `pos` itself stays in the entity's frame so the
	 * returned shapes (and the box intersection test) line up with the entity across the bounds.
	 */
	@WrapOperation(method = "computeNext", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/BlockGetter;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
	public BlockState getBlockState(BlockGetter getter, BlockPos pos, Operation<BlockState> original) {
		return original.call(getter, wrapped(pos));
	}

	@WrapOperation(method = "computeNext", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;isSuffocating(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z"))
	public boolean isSuffocating(BlockState state, BlockGetter getter, BlockPos pos, Operation<Boolean> original) {
		return original.call(state, getter, wrapped(pos));
	}

	@WrapOperation(method = "computeNext", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/shapes/CollisionContext;getCollisionShape(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/CollisionGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;"))
	public VoxelShape getCollisionShape(CollisionContext context, BlockState state, CollisionGetter getter, BlockPos pos, Operation<VoxelShape> original) {
		return original.call(context, state, getter, wrapped(pos));
	}

	/**
	 * Positions handed out (e.g. the supporting block) are wrapped; shapes stay in the entity's frame.
	 */
	@WrapOperation(method = "computeNext", at = @At(value = "INVOKE", target = "Ljava/util/function/BiFunction;apply(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
	public Object applyResult(BiFunction<Object, Object, Object> provider, Object pos, Object shape, Operation<Object> original) {
		if (this.serverLevel != null && pos instanceof BlockPos blockPos && this.serverLevel.getTransformer().Block.isOver(blockPos)) {
			pos = new BlockPos.MutableBlockPos().set(this.serverLevel.getTransformer().Block.wrap(blockPos));
		}
		return original.call(provider, pos, shape);
	}

	@Unique
	private BlockPos wrapped(BlockPos pos) {
		if (this.serverLevel == null) return pos;
		DimensionTransformer transformer = this.serverLevel.getTransformer();
		return transformer.Block.isOver(pos) ? transformer.Block.wrap(pos) : pos;
	}

	@Unique
	private static boolean isSameBox(AABB left, AABB right) {
		return left.minX == right.minX && left.minY == right.minY && left.minZ == right.minZ && left.maxX == right.maxX && left.maxY == right.maxY && left.maxZ == right.maxZ;
	}

	/**
	 * Vanilla cursor bounds. See {@link BlockCollisions} constructor.
	 * */
	@Unique
	private static Cursor3D createCursor(AABB box) {
		int minX = Mth.floor(box.minX - 1.0E-7) - 1;
		int maxX = Mth.floor(box.maxX + 1.0E-7) + 1;
		int minY = Mth.floor(box.minY - 1.0E-7) - 1;
		int maxY = Mth.floor(box.maxY + 1.0E-7) + 1;
		int minZ = Mth.floor(box.minZ - 1.0E-7) - 1;
		int maxZ = Mth.floor(box.maxZ + 1.0E-7) + 1;
		return new Cursor3D(minX, minY, minZ, maxX, maxY, maxZ);
	}
}
