package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.function.Function;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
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
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The two thin pipes a tube or panel hangs on below a ceiling, with its wires inside. They stand above the ends of the
 * lamp and can be made longer by putting more of them below each other. Lamps in a row share them.
 */
public final class HangingRodBlock extends Block {
	public static final MapCodec<HangingRodBlock> CODEC = simpleCodec(HangingRodBlock::new);
	/** The direction the lamp is long in. */
	public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
	public static final EnumProperty<Ends> ENDS = EnumProperty.create("ends", Ends.class);
	/** Whether it is the highest one, on the ceiling. */
	public static final BooleanProperty TOP = BooleanProperty.create("top");
	/** Whether it is the lowest one, on the lamp. */
	public static final BooleanProperty BOTTOM = BlockStateProperties.BOTTOM;

	/** Where the pipes are. The first end is in the west or north. */
	public enum Ends implements StringRepresentable {
		BOTH("both"), FIRST("first"), SECOND("second"),
		/** One in the middle, between others on both sides. */
		MIDDLE("middle");

		private final String name;

		Ends(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return name;
		}

		private static Ends of(boolean first, boolean second) {
			return first ? second ? BOTH : FIRST : second ? SECOND : MIDDLE;
		}
	}

	private final Function<BlockState, VoxelShape> shapes;

	public HangingRodBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X).setValue(ENDS, Ends.BOTH).setValue(TOP, true).setValue(BOTTOM, true));
		shapes = getShapeForEachState(HangingRodBlock::shape);
	}

	@Override
	protected MapCodec<HangingRodBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(AXIS, ENDS, TOP, BOTTOM);
	}

	/** Like the rods it is put below, otherwise along the view, as the lamps on a ceiling. */
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockState above = context.getLevel().getBlockState(context.getClickedPos().above());
		return connect(defaultBlockState().setValue(AXIS, above.is(this) ? above.getValue(AXIS) : context.getHorizontalDirection().getAxis()), context.getLevel(), context.getClickedPos());
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		return connect(state, level, pos);
	}

	/** The lowest one follows the lamp and the row it is in, those above follow the one below. */
	private BlockState connect(BlockState state, BlockGetter level, BlockPos pos) {
		BlockState below = level.getBlockState(pos.below());
		boolean bottom = !below.is(this);
		state = state.setValue(TOP, !level.getBlockState(pos.above()).is(this)).setValue(BOTTOM, bottom);
		if (!bottom) {
			return state.setValue(AXIS, below.getValue(AXIS)).setValue(ENDS, below.getValue(ENDS));
		}
		if (below.getBlock() instanceof LedTubeBlock && below.getValue(LedTubeBlock.FACING) == Direction.DOWN) {
			state = state.setValue(AXIS, LedTubeBlock.axis(below));
		}
		Direction.Axis axis = state.getValue(AXIS);
		return state.setValue(ENDS, Ends.of(!continues(level.getBlockState(pos.relative(axis.getNegative())), axis), !continues(level.getBlockState(pos.relative(axis.getPositive())), axis)));
	}

	private boolean continues(BlockState next, Direction.Axis axis) {
		return next.is(this) && next.getValue(AXIS) == axis && next.getValue(BOTTOM);
	}

	/** Whether a conduit on the ceiling that comes from this side meets a pipe. */
	static boolean isMetFrom(BlockState state, Direction side) {
		return state.getBlock() instanceof HangingRodBlock && state.getValue(TOP) && side.getAxis() == state.getValue(AXIS)
				&& has(state.getValue(ENDS), side.getAxisDirection() == Direction.AxisDirection.NEGATIVE);
	}

	private static boolean has(Ends ends, boolean first) {
		return ends == Ends.BOTH || ends == (first ? Ends.FIRST : Ends.SECOND);
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return turn(state, rotation::rotate);
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return turn(state, mirror::mirror);
	}

	private static BlockState turn(BlockState state, Function<Direction, Direction> turn) {
		Direction first = turn.apply(state.getValue(AXIS).getNegative());
		Ends ends = state.getValue(ENDS);
		if (first.getAxisDirection() == Direction.AxisDirection.POSITIVE && ends != Ends.MIDDLE) {
			ends = Ends.of(has(ends, false), has(ends, true));
		}
		return state.setValue(AXIS, first.getAxis()).setValue(ENDS, ends);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return shapes.apply(state);
	}

	private static VoxelShape shape(BlockState state) {
		Ends ends = state.getValue(ENDS);
		VoxelShape shape = ends == Ends.MIDDLE ? pipe(state, 8) : Shapes.empty();
		if (has(ends, true)) {
			shape = Shapes.or(shape, pipe(state, 2));
		}
		return has(ends, false) ? Shapes.or(shape, pipe(state, 14)) : shape;
	}

	private static VoxelShape pipe(BlockState state, double at) {
		return state.getValue(AXIS) == Direction.Axis.X ? box(at - 1, 0, 7, at + 1, 16, 9) : box(7, 0, at - 1, 9, 16, at + 1);
	}
}
