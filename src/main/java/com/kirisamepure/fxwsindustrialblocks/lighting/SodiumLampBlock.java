package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.List;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Floodlight. The hub in the middle of the block connects to other lamps, poles and the block it hangs on. The
 * cone shaped head in front of it can be tilted and is added to the block model by the client.
 */
public final class SodiumLampBlock extends LampBlock {
	public static final MapCodec<SodiumLampBlock> CODEC = simpleCodec(SodiumLampBlock::new);
	public static final EnumProperty<LampAngle> ANGLE = EnumProperty.create("angle", LampAngle.class);
	public static final Map<Direction, BooleanProperty> CONNECTIONS = PipeBlock.PROPERTY_BY_DIRECTION;
	/** From the centre of the block to the joint of the head, and from there to the lamp inside it. */
	public static final double JOINT = 8 / 16.0;
	public static final double LENS = 5 / 16.0;

	private final Function<BlockState, VoxelShape> shapes;

	public SodiumLampBlock(Properties properties) {
		super(properties);
		BlockState state = stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(COLOR, LampColor.YELLOW).setValue(ANGLE, LampAngle.DEG_45);
		for (BooleanProperty connection : CONNECTIONS.values()) {
			state = state.setValue(connection, false);
		}
		registerDefaultState(state);
		shapes = getShapeForEachState(SodiumLampBlock::makeShape);
	}

	private static VoxelShape makeShape(BlockState state) {
		VoxelShape shape = box(5, 5, 5, 11, 11, 11);
		for (Direction side : Direction.values()) {
			if (state.getValue(CONNECTIONS.get(side))) {
				shape = Shapes.or(shape, arm(side));
			}
		}
		return Shapes.or(shape, switch (state.getValue(FACING)) {
			case SOUTH -> box(3, 3, 11, 13, 13, 16);
			case WEST -> box(0, 3, 3, 5, 13, 13);
			case EAST -> box(11, 3, 3, 16, 13, 13);
			default -> box(3, 3, 0, 13, 13, 5);
		});
	}

	/** From the centre to one side of the block, as thick as a pole. */
	static VoxelShape arm(Direction side) {
		return switch (side) {
			case DOWN -> box(6, 0, 6, 10, 6, 10);
			case UP -> box(6, 10, 6, 10, 16, 10);
			case NORTH -> box(6, 6, 0, 10, 10, 6);
			case SOUTH -> box(6, 6, 10, 10, 10, 16);
			case WEST -> box(0, 6, 6, 6, 10, 10);
			case EAST -> box(10, 6, 6, 16, 10, 10);
		};
	}

	@Override
	protected MapCodec<SodiumLampBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, COLOR, ANGLE);
		CONNECTIONS.values().forEach(builder::add);
	}

	@Override
	public List<Property<?>> settings() {
		return List.of(COLOR, ANGLE);
	}

	@Override
	public LampBeam beam(BlockState state, BlockPos pos) {
		int degrees = state.getValue(ANGLE).degrees();
		double tilt = Math.toRadians(degrees);
		Vec3 origin = new Vec3(0, -Math.sin(tilt) * LENS, JOINT + Math.cos(tilt) * LENS);
		return LampBeam.of(pos, state.getValue(FACING), origin, degrees, 36, 96, 14);
	}

	/** Next to another lamp it continues the row with the same settings, otherwise it faces like the clicked side or the player. */
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockPos pos = context.getClickedPos();
		Direction side = context.getClickedFace();
		BlockState clicked = context.getLevel().getBlockState(pos.relative(side.getOpposite()));
		BlockState state = defaultBlockState();
		if (clicked.is(this)) {
			state = state.setValue(FACING, clicked.getValue(FACING)).setValue(COLOR, clicked.getValue(COLOR)).setValue(ANGLE, clicked.getValue(ANGLE));
		} else {
			state = state.setValue(FACING, side.getAxis().isHorizontal() ? side : context.getHorizontalDirection().getOpposite());
		}
		for (Direction direction : Direction.values()) {
			BlockPos neighbor = pos.relative(direction);
			state = state.setValue(CONNECTIONS.get(direction), connects(state, context.getLevel(), direction, neighbor, context.getLevel().getBlockState(neighbor)));
		}
		return state;
	}

	private static boolean connects(BlockState state, LevelReader level, Direction direction, BlockPos neighborPos, BlockState neighbor) {
		if (neighbor.getBlock() instanceof SodiumLampBlock || neighbor.getBlock() instanceof LampPoleBlock) {
			return true;
		}
		return (direction.getAxis().isVertical() || direction == state.getValue(FACING).getOpposite())
				&& neighbor.isFaceSturdy(level, neighborPos, direction.getOpposite());
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		return state.setValue(CONNECTIONS.get(direction), connects(state, level, direction, neighborPos, neighbor));
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return moveConnections(state, super.rotate(state, rotation), CONNECTIONS, rotation::rotate);
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return moveConnections(state, super.mirror(state, mirror), CONNECTIONS, mirror::mirror);
	}

	static BlockState moveConnections(BlockState from, BlockState to, Map<Direction, BooleanProperty> connections, Function<Direction, Direction> move) {
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			to = to.setValue(connections.get(move.apply(direction)), from.getValue(connections.get(direction)));
		}
		return to;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return shapes.apply(state);
	}
}
