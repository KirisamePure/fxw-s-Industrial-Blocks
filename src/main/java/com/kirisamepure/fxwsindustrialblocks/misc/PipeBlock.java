package com.kirisamepure.fxwsindustrialblocks.misc;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A drain pipe. It has an arm to each side it goes to, two arms facing each other when it stands alone. Two pipes are
 * joined if each has an arm to the other. Only placing a pipe joins it, so rows of pipes can lie side by side.
 */
public class PipeBlock extends Block implements SimpleWaterloggedBlock {
	public static final MapCodec<PipeBlock> CODEC = codec(PipeBlock::new);
	public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
	/** A ring that holds the pipe, on straight pieces only. */
	public static final BooleanProperty CLAMP = BooleanProperty.create("clamp");
	/** Counted by the place in the world, so clamps of pipes side by side are next to each other. */
	private static final int CLAMP_DISTANCE = 5;
	private static final Direction[] SIDES = Direction.values();
	private static final BooleanProperty[] ARMS = {BlockStateProperties.DOWN, BlockStateProperties.UP, BlockStateProperties.NORTH, BlockStateProperties.SOUTH,
			BlockStateProperties.WEST, BlockStateProperties.EAST};
	private static final Map<Integer, VoxelShape> SHAPES = new ConcurrentHashMap<>();

	private final PipeSize size;
	private final boolean white;

	interface Factory<T> {
		T create(PipeSize size, boolean white, Properties properties);
	}

	public PipeBlock(PipeSize size, boolean white, Properties properties) {
		super(properties);
		this.size = size;
		this.white = white;
		BlockState state = stateDefinition.any().setValue(WATERLOGGED, false);
		registerDefaultState(withArms(state.trySetValue(CLAMP, false), along(Direction.Axis.Z)));
	}

	static <T extends PipeBlock> MapCodec<T> codec(Factory<T> factory) {
		return RecordCodecBuilder.mapCodec(instance -> instance.group(PipeSize.CODEC.fieldOf("size").forGetter(PipeBlock::size),
				Codec.BOOL.fieldOf("white").forGetter(PipeBlock::isWhite), propertiesCodec()).apply(instance, factory::create));
	}

	@Override
	protected MapCodec<? extends PipeBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(ARMS).add(WATERLOGGED).add(extra());
	}

	/** What only this kind of pipe has. Called before the constructor. */
	protected Property<?> extra() {
		return CLAMP;
	}

	public PipeSize size() {
		return size;
	}

	public boolean isWhite() {
		return white;
	}

	/** Where its valve is, nothing can be joined there. */
	@Nullable
	public static Direction valve(BlockState state) {
		return state.getOptionalValue(ValvePipeBlock.VALVE).orElse(null);
	}

	/** One bit for each side. */
	public static int arms(BlockState state) {
		int arms = 0;
		for (Direction side : SIDES) {
			arms |= state.getValue(ARMS[side.ordinal()]) ? bit(side) : 0;
		}
		return arms;
	}

	static BlockState withArms(BlockState state, int arms) {
		for (Direction side : SIDES) {
			state = state.setValue(ARMS[side.ordinal()], (arms & bit(side)) != 0);
		}
		return state;
	}

	public static int bit(Direction side) {
		return 1 << side.ordinal();
	}

	private static int along(Direction.Axis axis) {
		return bit(axis.getPositive()) | bit(axis.getNegative());
	}

	/** The axis if these arms make a straight pipe, otherwise null. */
	@Nullable
	public static Direction.Axis straight(int arms) {
		for (Direction.Axis axis : Direction.Axis.VALUES) {
			if (arms == along(axis)) {
				return axis;
			}
		}
		return null;
	}

	boolean isSame(BlockState other) {
		return other.getBlock() instanceof PipeBlock pipe && pipe.size == size && pipe.white == white;
	}

	private static boolean hasArm(BlockState state, Direction side) {
		return state.getValue(ARMS[side.ordinal()]);
	}

	/** The arms that go on in the pipe next to them. */
	public static int joined(BlockGetter level, BlockPos pos, BlockState state) {
		int joined = 0;
		for (Direction side : SIDES) {
			if (hasArm(state, side)) {
				BlockState next = level.getBlockState(pos.relative(side));
				joined |= ((PipeBlock) state.getBlock()).isSame(next) && hasArm(next, side.getOpposite()) ? bit(side) : 0;
			}
		}
		return joined;
	}

	/** Without arms that lead nowhere, as far as it is still a pipe. */
	static BlockState tidy(BlockGetter level, BlockPos pos, BlockState state) {
		int arms = arms(state);
		int joined = joined(level, pos, state);
		Direction valve = valve(state);
		int free = valve == null ? -1 : ~bit(valve);
		if (Integer.bitCount(joined) >= 2) {
			arms = joined;
		} else {
			// The only joined arm goes straight on, unless that is a branch of a pipe with two open ends.
			int pair = 0;
			for (Direction.Axis axis : Direction.Axis.VALUES) {
				if ((arms & along(axis)) == along(axis) && (pair == 0 || (pair & joined) != 0)) {
					pair = along(axis);
				}
			}
			if (pair == 0) {
				int left = joined != 0 ? joined : arms;
				pair = along(left != 0 ? SIDES[Integer.numberOfTrailingZeros(left)].getAxis() : Direction.Axis.Z);
			}
			arms = (joined | pair) & free;
		}
		state = withArms(state, arms);
		Direction.Axis axis = straight(arms);
		return state.trySetValue(CLAMP, axis != null && Math.floorMod(pos.get(axis), CLAMP_DISTANCE) == 0);
	}

	/** Like a log, or along the surface and the view while sneaking. */
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction side = context.getClickedFace();
		Direction.Axis axis = side.getAxis();
		if (context.isSecondaryUseActive()) {
			axis = axis.isVertical() ? context.getHorizontalDirection().getAxis() : side.getClockWise().getAxis();
		}
		return tidy(context.getLevel(), context.getClickedPos(), withArms(defaultBlockState(), along(axis))
				.setValue(WATERLOGGED, context.getLevel().getFluidState(context.getClickedPos()).getType() == Fluids.WATER));
	}

	/**
	 * Joins a new pipe to those around it: where its ends are, and where the open end of another one meets it.
	 *
	 * @param clicked where the pipe is that it was put on, which it is joined to in any case
	 */
	static void join(Level level, BlockPos pos, @Nullable Direction clicked) {
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof PipeBlock pipe)) {
			return;
		}
		for (Direction side : SIDES) {
			BlockPos place = pos.relative(side);
			BlockState next = level.getBlockState(place);
			if (!pipe.isSame(next) || valve(state) == side || valve(next) == side.getOpposite()) {
				continue;
			}
			if (hasArm(next, side.getOpposite())) {
				state = state.setValue(ARMS[side.ordinal()], true);
			} else if (hasArm(state, side) && (side == clicked || !turnsAround(level, pos, pipe, side, next))) {
				level.setBlock(place, next.setValue(ARMS[side.getOpposite().ordinal()], true), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				state = state.setValue(ARMS[side.ordinal()], true);
			}
		}
		level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		for (Direction side : SIDES) {
			BlockPos place = pos.relative(side);
			BlockState next = level.getBlockState(place);
			if (pipe.isSame(next)) {
				level.setBlock(place, tidy(level, place, next), Block.UPDATE_ALL);
			}
		}
		level.setBlock(pos, tidy(level, pos, state), Block.UPDATE_ALL);
	}

	/** Whether the pipe ahead belongs to a row beside this one that turns in front of it. This one is about to turn as well. */
	private static boolean turnsAround(Level level, BlockPos pos, PipeBlock pipe, Direction ahead, BlockState next) {
		for (Direction side : SIDES) {
			if (side.getAxis() != ahead.getAxis() && hasArm(next, side)) {
				BlockState beside = level.getBlockState(pos.relative(side));
				BlockState corner = level.getBlockState(pos.relative(side).relative(ahead));
				if (pipe.isSame(beside) && hasArm(beside, ahead) && pipe.isSame(corner) && hasArm(corner, ahead.getOpposite()) && hasArm(corner, side.getOpposite())) {
					return true;
				}
			}
		}
		return false;
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		if (state.getValue(WATERLOGGED)) {
			ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
		}
		return tidy(level, pos, state);
	}

	@Override
	protected FluidState getFluidState(BlockState state) {
		return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return turn(state, rotation::rotate);
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return turn(state, mirror::mirror);
	}

	private static BlockState turn(BlockState state, UnaryOperator<Direction> turn) {
		int arms = 0;
		for (Direction side : SIDES) {
			arms |= hasArm(state, side) ? bit(turn.apply(side)) : 0;
		}
		Direction valve = valve(state);
		return withArms(valve == null ? state : state.setValue(ValvePipeBlock.VALVE, turn.apply(valve)), arms);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		Direction valve = valve(state);
		int key = ((arms(state) << 3 | (valve == null ? 7 : valve.ordinal())) << 1 | (state.getValueOrElse(CLAMP, false) ? 1 : 0)) << 2 | size.ordinal();
		return SHAPES.computeIfAbsent(key, unused -> shape(state));
	}

	private VoxelShape shape(BlockState state) {
		double radius = size.radius();
		int arms = arms(state);
		VoxelShape shape = Block.box(8 - radius, 8 - radius, 8 - radius, 8 + radius, 8 + radius, 8 + radius);
		for (Direction side : SIDES) {
			if ((arms & bit(side)) != 0) {
				shape = Shapes.or(shape, part(side, 0, 8, radius));
			}
		}
		Direction valve = valve(state);
		if (valve != null) {
			shape = Shapes.or(shape, part(valve, 0, size.capEnd(), size.capRadius()));
		}
		Direction.Axis axis = straight(arms);
		if (axis != null && state.getValueOrElse(CLAMP, false)) {
			shape = Shapes.or(shape, part(axis.getPositive(), -1, 1, size.clampRadius()));
		}
		return shape;
	}

	/** A box around the line from the middle to a side. */
	private static VoxelShape part(Direction side, double from, double to, double half) {
		double[] min = {8 - half, 8 - half, 8 - half};
		double[] max = {8 + half, 8 + half, 8 + half};
		int along = side.getAxis().ordinal();
		boolean ahead = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
		min[along] = ahead ? 8 + from : 8 - to;
		max[along] = ahead ? 8 + to : 8 - from;
		return Block.box(min[0], min[1], min[2], max[0], max[1], max[2]);
	}
}
