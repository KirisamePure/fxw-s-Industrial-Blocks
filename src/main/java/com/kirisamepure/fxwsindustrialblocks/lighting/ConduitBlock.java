package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.List;
import java.util.function.Function;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Thin pipe for the wires of lamps, on a ceiling, wall or floor. It joins other conduits, tubes, panels, hanging rods
 * and switches by itself, also around the corner from a ceiling to a wall.
 */
public final class ConduitBlock extends Block {
	public static final MapCodec<ConduitBlock> CODEC = simpleCodec(ConduitBlock::new);
	/** Away from the surface it is mounted on. */
	public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;
	/**
	 * Its four sides in a circle: north, east, south and west on a ceiling or floor. On a wall up, then the side that is
	 * clockwise of the facing, down, and the other side.
	 */
	public static final List<EnumProperty<ConduitArm>> ARMS = List.of(arm("first"), arm("second"), arm("third"), arm("fourth"));
	private static final Direction[] FLAT = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
	private static final double HALF = 0.75;
	private static final double HEIGHT = 1.5;

	private final Function<BlockState, VoxelShape> shapes;

	public ConduitBlock(Properties properties) {
		super(properties);
		BlockState state = stateDefinition.any().setValue(FACING, Direction.DOWN);
		for (int i = 0; i < 4; i++) {
			state = state.setValue(ARMS.get(i), i % 2 == 0 ? ConduitArm.PIPE : ConduitArm.NONE);
		}
		registerDefaultState(state);
		shapes = getShapeForEachState(ConduitBlock::shape);
	}

	private static EnumProperty<ConduitArm> arm(String name) {
		return EnumProperty.create(name, ConduitArm.class);
	}

	@Override
	protected MapCodec<ConduitBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
		ARMS.forEach(builder::add);
	}

	static Direction side(Direction facing, int arm) {
		if (facing.getAxis().isVertical()) {
			return FLAT[arm];
		}
		return switch (arm) {
			case 0 -> Direction.UP;
			case 1 -> facing.getClockWise();
			case 2 -> Direction.DOWN;
			default -> facing.getCounterClockWise();
		};
	}

	/** Clicked on the end of a conduit or lamp it goes on from there, otherwise it runs along the view, on a wall upright. */
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction side = context.getClickedFace();
		BlockState clicked = context.getLevel().getBlockState(context.getClickedPos().relative(side.getOpposite()));
		// Next to the upper end of a rod it is on the ceiling.
		Direction facing = clicked.getBlock() instanceof HangingRodBlock && side.getAxis().isHorizontal() ? Direction.DOWN : continued(clicked, side);
		boolean across;
		if (facing != null) {
			across = side(facing, 1).getAxis() == side.getAxis();
		} else {
			facing = side;
			across = side.getAxis().isVertical() && context.getHorizontalDirection().getAxis() == Direction.Axis.X;
		}
		BlockState state = defaultBlockState().setValue(FACING, facing);
		for (int i = 0; i < 4; i++) {
			state = state.setValue(ARMS.get(i), i % 2 == 1 == across ? ConduitArm.PIPE : ConduitArm.NONE);
		}
		return connect(state, context.getLevel(), context.getClickedPos());
	}

	/** How something is mounted that is put next to the clicked conduit, lamp or switch instead of on top of it, otherwise null. */
	static Direction continued(BlockState clicked, Direction side) {
		Direction facing = clicked.getBlock() instanceof ConduitBlock || clicked.getBlock() instanceof LedTubeBlock || clicked.getBlock() instanceof SwitchBlock ? clicked.getValue(FACING) : null;
		return facing == null || facing.getAxis() == side.getAxis() ? null : facing;
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		return connect(state, level, pos);
	}

	private static BlockState connect(BlockState state, BlockGetter level, BlockPos pos) {
		Direction facing = state.getValue(FACING);
		ConduitArm[] arms = new ConduitArm[4];
		BlockState front = level.getBlockState(pos.relative(facing));
		int count = 0;
		for (int i = 0; i < 4; i++) {
			arms[i] = arm(level, pos, facing, side(facing, i), front);
			count += arms[i] == ConduitArm.PIPE || arms[i] == ConduitArm.BEND ? 1 : 0;
		}
		// One that only passes a lamp does not turn to it.
		boolean passes = count >= 2;
		count = 0;
		int last = 0;
		for (int i = 0; i < 4; i++) {
			if (arms[i] == ConduitArm.LAMP && passes) {
				arms[i] = ConduitArm.NONE;
			}
			if (arms[i] != ConduitArm.NONE) {
				count++;
				last = i;
			}
		}
		if (count == 0) {
			// Alone it stays as it was.
			last = state.getValue(ARMS.get(1)) != ConduitArm.NONE && state.getValue(ARMS.get(3)) != ConduitArm.NONE ? 1 : 0;
			arms[last] = ConduitArm.PIPE;
		}
		if (count <= 1) {
			arms[(last + 2) % 4] = ConduitArm.PIPE;
		}
		for (int i = 0; i < 4; i++) {
			state = state.setValue(ARMS.get(i), arms[i]);
		}
		return state;
	}

	private static ConduitArm arm(BlockGetter level, BlockPos pos, Direction facing, Direction side, BlockState front) {
		BlockState next = level.getBlockState(pos.relative(side));
		if ((next.getBlock() instanceof ConduitBlock || next.getBlock() instanceof SwitchBlock) && (next.getValue(FACING) == facing || next.getValue(FACING) == side.getOpposite())) {
			return ConduitArm.PIPE;
		}
		if (next.getBlock() instanceof LedTubeBlock && next.getValue(FACING) == facing) {
			return LedTubeBlock.axis(next) == side.getAxis() ? ConduitArm.PIPE : ConduitArm.LAMP;
		}
		if (facing == Direction.DOWN && HangingRodBlock.isMetOnCeiling(next)) {
			return ConduitArm.PIPE;
		}
		return (front.getBlock() instanceof ConduitBlock || front.getBlock() instanceof SwitchBlock) && front.getValue(FACING) == side.getOpposite() ? ConduitArm.BEND : ConduitArm.NONE;
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
		Circuits.changed(level, pos);
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		Circuits.changed(level, pos);
	}

	/** What it does on that side. */
	static ConduitArm arm(BlockState state, Direction side) {
		for (int i = 0; i < 4; i++) {
			if (side(state.getValue(FACING), i) == side) {
				return state.getValue(ARMS.get(i));
			}
		}
		return ConduitArm.NONE;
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
		Direction before = state.getValue(FACING);
		Direction after = turn.apply(before);
		BlockState turned = state.setValue(FACING, after);
		for (int from = 0; from < 4; from++) {
			for (int to = 0; to < 4; to++) {
				if (turn.apply(side(before, from)) == side(after, to)) {
					turned = turned.setValue(ARMS.get(to), state.getValue(ARMS.get(from)));
				}
			}
		}
		return turned;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return shapes.apply(state);
	}

	private static VoxelShape shape(BlockState state) {
		Direction facing = state.getValue(FACING);
		VoxelShape shape = part(facing, side(facing, 0), -1.5, 1.5, 0, HEIGHT, 1.5);
		for (int i = 0; i < 4; i++) {
			ConduitArm arm = state.getValue(ARMS.get(i));
			if (arm != ConduitArm.NONE) {
				shape = Shapes.or(shape, part(facing, side(facing, i), 0, 8, 0, HEIGHT, HALF));
			}
			if (arm == ConduitArm.BEND) {
				shape = Shapes.or(shape, part(facing, side(facing, i), 8 - HEIGHT, 8, 0, 16, HALF));
			}
		}
		return shape;
	}

	/** A box given by how far it goes from the middle to a side, from the surface, and to both sides of that. */
	static VoxelShape part(Direction facing, Direction side, double from, double to, double low, double high, double half) {
		double[] min = {8 - half, 8 - half, 8 - half};
		double[] max = {8 + half, 8 + half, 8 + half};
		int along = side.getAxis().ordinal();
		boolean ahead = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
		min[along] = ahead ? 8 + from : 8 - to;
		max[along] = ahead ? 8 + to : 8 - from;
		int away = facing.getAxis().ordinal();
		boolean up = facing.getAxisDirection() == Direction.AxisDirection.POSITIVE;
		min[away] = up ? low : 16 - high;
		max[away] = up ? high : 16 - low;
		return box(min[0], min[1], min[2], max[0], max[1], max[2]);
	}
}
