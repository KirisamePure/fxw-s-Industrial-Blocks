package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.List;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Narrow strong beam that can be aimed. While it stands still it is a floodlight like the sodium lamp, with real light.
 * Real light that moves would have to be worked out again all the time, so while it sweeps only the client shows it.
 */
public final class SearchlightBlock extends LampBlock {
	public static final MapCodec<SearchlightBlock> CODEC = simpleCodec(SearchlightBlock::new);
	/** Steps of 22.5 degrees from south. */
	public static final IntegerProperty ROTATION = BlockStateProperties.ROTATION_16;
	public static final EnumProperty<SearchAngle> ANGLE = EnumProperty.create("angle", SearchAngle.class);
	public static final EnumProperty<SearchSweep> SWEEP = EnumProperty.create("sweep", SearchSweep.class);
	public static final BooleanProperty ON = LighthouseBlock.ON;
	public static final double RANGE = 96;
	public static final double HALF_ANGLE = 7;
	/** Height of the joint above the centre of the block, and from there to the lamp. */
	public static final double JOINT = 3 / 16.0;
	private static final double LENS = 4 / 16.0;
	private static final VoxelShape SHAPE = Shapes.or(box(3, 0, 3, 13, 4, 13), box(2, 4, 2, 14, 16, 14));

	public SearchlightBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(ROTATION, 0).setValue(ANGLE, SearchAngle.DOWN_15).setValue(SWEEP, SearchSweep.OFF)
				.setValue(COLOR, LampColor.WHITE).setValue(ON, true));
	}

	@Override
	protected MapCodec<SearchlightBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(ROTATION, ANGLE, SWEEP, COLOR, ON);
	}

	@Override
	public List<Property<?>> settings() {
		return List.of(ON, COLOR, ROTATION, ANGLE, SWEEP);
	}

	public static boolean isSweeping(BlockState state) {
		return state.getValue(ON) && state.getValue(SWEEP) != SearchSweep.OFF;
	}

	/** Like the yaw of an entity, in degrees. */
	public static double yaw(BlockState state) {
		return state.getValue(ROTATION) * 22.5;
	}

	/** Null while there is no real light. */
	@Override
	public LampBeam beam(BlockState state, BlockPos pos) {
		return state.getValue(ON) && !isSweeping(state) ? beam(state, pos, 0) : null;
	}

	/** @param offset degrees from the middle */
	public static LampBeam beam(BlockState state, BlockPos pos, double offset) {
		double yaw = Math.toRadians(yaw(state) + offset);
		double down = Math.toRadians(state.getValue(ANGLE).down());
		Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
		Vec3 right = new Vec3(-forward.z, 0, forward.x);
		Vec3 axis = forward.scale(Math.cos(down)).add(0, -Math.sin(down), 0);
		Vec3 up = forward.scale(Math.sin(down)).add(0, Math.cos(down), 0);
		// The lens moves a little with the head, but light that turns around one point needs no new shadows.
		Vec3 joint = Vec3.atCenterOf(pos).add(0, JOINT, 0);
		return new LampBeam(pos, isSweeping(state) ? joint : joint.add(axis.scale(LENS)), axis, right, up, Math.toRadians(HALF_ANGLE), RANGE, 14);
	}

	/** Shines where the player looks. */
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(ROTATION, RotationSegment.convertToSegment(context.getRotation()));
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(ROTATION, rotation.rotate(state.getValue(ROTATION), 16));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.setValue(ROTATION, mirror.mirror(state.getValue(ROTATION), 16));
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}
}
