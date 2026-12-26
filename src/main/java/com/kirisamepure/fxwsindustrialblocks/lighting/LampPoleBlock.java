package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.Map;
import java.util.function.Function;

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
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class LampPoleBlock extends Block {
	public static final MapCodec<LampPoleBlock> CODEC = simpleCodec(LampPoleBlock::new);
	/** Stands on a block: shows the foot. */
	public static final BooleanProperty BASE = BooleanProperty.create("base");
	/** Nothing above: shows the cap. */
	public static final BooleanProperty CAP = BooleanProperty.create("cap");
	/** Arms to lamps beside the pole. */
	public static final Map<Direction, BooleanProperty> ARMS = PipeBlock.PROPERTY_BY_DIRECTION;

	private final Function<BlockState, VoxelShape> shapes;

	public LampPoleBlock(Properties properties) {
		super(properties);
		BlockState state = stateDefinition.any().setValue(BASE, false).setValue(CAP, false);
		for (Direction side : Direction.Plane.HORIZONTAL) {
			state = state.setValue(ARMS.get(side), false);
		}
		registerDefaultState(state);
		shapes = getShapeForEachState(LampPoleBlock::makeShape);
	}

	private static VoxelShape makeShape(BlockState state) {
		VoxelShape shape = box(6, 0, 6, 10, 16, 10);
		if (state.getValue(BASE)) {
			shape = Shapes.or(shape, box(2, 0, 2, 14, 2, 14), box(4, 2, 4, 12, 5, 12));
		}
		for (Direction side : Direction.Plane.HORIZONTAL) {
			if (state.getValue(ARMS.get(side))) {
				shape = Shapes.or(shape, SodiumLampBlock.arm(side));
			}
		}
		return shape;
	}

	@Override
	protected MapCodec<LampPoleBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(BASE, CAP);
		Direction.Plane.HORIZONTAL.forEach(side -> builder.add(ARMS.get(side)));
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockState state = defaultBlockState();
		for (Direction direction : Direction.values()) {
			BlockPos neighbor = context.getClickedPos().relative(direction);
			state = connect(state, context.getLevel(), direction, neighbor, context.getLevel().getBlockState(neighbor));
		}
		return state;
	}

	private static BlockState connect(BlockState state, LevelReader level, Direction direction, BlockPos neighborPos, BlockState neighbor) {
		boolean lamp = neighbor.getBlock() instanceof SodiumLampBlock;
		if (direction.getAxis().isHorizontal()) {
			return state.setValue(ARMS.get(direction), lamp);
		}
		boolean joined = lamp || neighbor.getBlock() instanceof LampPoleBlock;
		boolean solid = !joined && neighbor.isFaceSturdy(level, neighborPos, direction.getOpposite(), SupportType.CENTER);
		return direction == Direction.DOWN ? state.setValue(BASE, solid) : state.setValue(CAP, !joined && !solid);
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		return connect(state, level, direction, neighborPos, neighbor);
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return SodiumLampBlock.moveConnections(state, state, ARMS, rotation::rotate);
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return SodiumLampBlock.moveConnections(state, state, ARMS, mirror::mirror);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return shapes.apply(state);
	}
}
