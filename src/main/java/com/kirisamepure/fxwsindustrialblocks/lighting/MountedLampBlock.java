package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Sits on any side of a block and points away from it. */
abstract class MountedLampBlock extends LampBlock {
	public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;

	/** Half the width, and the height, in pixels. */
	private final int radius;
	private final int height;

	protected MountedLampBlock(Properties properties, int radius, int height) {
		super(properties);
		this.radius = radius;
		this.height = height;
	}

	@Override
	public boolean isFloodlight() {
		return false;
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getClickedFace());
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		int a = 8 - radius;
		int b = 8 + radius;
		return switch (state.getValue(FACING)) {
			case UP -> box(a, 0, a, b, height, b);
			case DOWN -> box(a, 16 - height, a, b, 16, b);
			case NORTH -> box(a, a, 16 - height, b, b, 16);
			case SOUTH -> box(a, a, 0, b, b, height);
			case WEST -> box(16 - height, a, a, 16, b, b);
			case EAST -> box(0, a, a, height, b, b);
		};
	}
}
