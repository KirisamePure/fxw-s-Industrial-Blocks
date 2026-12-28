package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.List;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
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
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Square column that shines on all sides. Blocks on top of each other are one lamp: they join without a seam and always
 * have the same settings. It stands on a {@link ColumnBaseBlock} or on its own.
 */
public final class ColumnLightBlock extends LampBlock {
	public static final MapCodec<ColumnLightBlock> CODEC = simpleCodec(ColumnLightBlock::new);
	public static final EnumProperty<LedColor> COLOR = LedTubeBlock.COLOR;
	public static final IntegerProperty BRIGHTNESS = LedTubeBlock.BRIGHTNESS;
	/** The column goes on above. */
	public static final BooleanProperty UP = BlockStateProperties.UP;
	/** The column or its base goes on below. */
	public static final BooleanProperty DOWN = BlockStateProperties.DOWN;
	static final VoxelShape SHAPE = box(6, 0, 6, 10, 16, 10);
	/** In a tall column one block out of this many is enough to colour the light around it. */
	private static final int SPACING = 4;

	public ColumnLightBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(COLOR, LedColor.WARM).setValue(BRIGHTNESS, 15).setValue(UP, false).setValue(DOWN, false));
	}

	@Override
	protected MapCodec<ColumnLightBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(COLOR, BRIGHTNESS, UP, DOWN);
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
		BlockState state = defaultBlockState();
		BlockPos pos = context.getClickedPos();
		// Below last: that is what it is built on.
		state = connect(state, Direction.UP, context.getLevel().getBlockState(pos.above()));
		return connect(state, Direction.DOWN, context.getLevel().getBlockState(pos.below()));
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		return connect(state, direction, neighbor);
	}

	/** Takes over the settings of the neighbour, which passes them on along the whole column. */
	private static BlockState connect(BlockState state, Direction direction, BlockState neighbor) {
		if (direction.getAxis().isHorizontal()) {
			return state;
		}
		boolean light = neighbor.getBlock() instanceof ColumnLightBlock;
		if (light) {
			state = state.setValue(COLOR, neighbor.getValue(COLOR)).setValue(BRIGHTNESS, neighbor.getValue(BRIGHTNESS));
		}
		return direction == Direction.UP ? state.setValue(UP, light) : state.setValue(DOWN, light || neighbor.getBlock() instanceof ColumnBaseBlock);
	}

	@Override
	public LampBeam beam(BlockState state, BlockPos pos) {
		return !state.getValue(UP) || Math.floorMod(pos.getY(), SPACING) == 0 ? LampBeam.allAround(pos, Vec3.atCenterOf(pos), 12) : null;
	}

	/** One for the whole column, which its lowest block has. */
	@Override
	public LampHalo halo(BlockGetter level, BlockState state, BlockPos pos) {
		if (level.getBlockState(pos.below()).is(this)) {
			return null;
		}
		int height = 1;
		while (level.getBlockState(pos.above(height)).is(this)) {
			height++;
		}
		return new LampHalo(Vec3.atBottomCenterOf(pos).add(0, height / 2.0, 0), 1.6, height / 2.0 - 0.2, state.getValue(BRIGHTNESS) / 15.0F * 0.5F, !state.getValue(DOWN));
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
