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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Knee-high light beside a path or on a lawn. */
public final class BollardLightBlock extends LampBlock {
	public static final MapCodec<BollardLightBlock> CODEC = simpleCodec(BollardLightBlock::new);
	public static final EnumProperty<LedColor> COLOR = LedTubeBlock.COLOR;
	public static final IntegerProperty BRIGHTNESS = LedTubeBlock.BRIGHTNESS;
	private static final VoxelShape SHAPE = box(5, 0, 5, 11, 16, 11);
	/** Height of the lamp above the centre of the block. */
	private static final double LAMP = 4.25 / 16;

	public BollardLightBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(COLOR, LedColor.COOL).setValue(BRIGHTNESS, 12));
	}

	@Override
	protected MapCodec<BollardLightBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(COLOR, BRIGHTNESS);
	}

	@Override
	public List<Property<?>> settings() {
		return List.of(BRIGHTNESS, COLOR);
	}

	@Override
	public boolean isFloodlight() {
		return false;
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState();
	}

	@Override
	public LampBeam beam(BlockState state, BlockPos pos) {
		return LampBeam.allAround(pos, Vec3.atCenterOf(pos).add(0, LAMP, 0), 10);
	}

	@Override
	public LampHalo halo(BlockGetter level, BlockState state, BlockPos pos) {
		return new LampHalo(Vec3.atCenterOf(pos).add(0, LAMP, 0), 1.2, 0, state.getValue(BRIGHTNESS) / 15.0F * 0.6F, false);
	}

	@Override
	public LampStyle style(BlockState state) {
		return state.getValue(COLOR).style();
	}

	@Override
	public float strength(BlockState state) {
		return state.getValue(BRIGHTNESS) / 15.0F * 0.5F;
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state;
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}
}
