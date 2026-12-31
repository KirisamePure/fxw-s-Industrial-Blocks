package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.Map;
import java.util.function.Function;
import java.util.function.UnaryOperator;

import com.google.common.collect.Maps;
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
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The thin pipe a tube or panel hangs on below a ceiling, with its wires inside. It is in the middle of the block and
 * can be made longer by putting more of them below each other. Conduits can be joined to both ends.
 */
public final class HangingRodBlock extends Block {
	public static final MapCodec<HangingRodBlock> CODEC = simpleCodec(HangingRodBlock::new);
	/** Whether it is the highest one, on the ceiling. */
	public static final BooleanProperty TOP = BooleanProperty.create("top");
	/** Whether it is the lowest one, on the lamp. */
	public static final BooleanProperty BOTTOM = BlockStateProperties.BOTTOM;
	/** Whether it hangs on a conduit on the ceiling, one block higher. It reaches up to that. */
	public static final BooleanProperty CONDUIT = BooleanProperty.create("conduit");
	/** The sides on which a conduit on the ceiling comes to its upper end. */
	public static final Map<Direction, BooleanProperty> ARMS = Maps.filterKeys(PipeBlock.PROPERTY_BY_DIRECTION, Direction.Plane.HORIZONTAL::test);

	private final Function<BlockState, VoxelShape> shapes;

	public HangingRodBlock(Properties properties) {
		super(properties);
		BlockState state = stateDefinition.any().setValue(TOP, true).setValue(BOTTOM, true).setValue(CONDUIT, false);
		for (BooleanProperty arm : ARMS.values()) {
			state = state.setValue(arm, false);
		}
		registerDefaultState(state);
		shapes = getShapeForEachState(HangingRodBlock::shape);
	}

	@Override
	protected MapCodec<HangingRodBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(TOP, BOTTOM, CONDUIT);
		ARMS.values().forEach(builder::add);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return connect(defaultBlockState(), context.getLevel(), context.getClickedPos());
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		return connect(state, level, pos);
	}

	private BlockState connect(BlockState state, LevelReader level, BlockPos pos) {
		state = state.setValue(TOP, !level.getBlockState(pos.above()).is(this)).setValue(BOTTOM, !level.getBlockState(pos.below()).is(this))
				.setValue(CONDUIT, isOnCeiling(level.getBlockState(pos.above())));
		return meet(state, level, pos);
	}

	/** With arms to all conduits beside its upper end. */
	static BlockState meet(BlockState state, LevelReader level, BlockPos pos) {
		boolean met = isMetOnCeiling(state);
		for (Map.Entry<Direction, BooleanProperty> arm : ARMS.entrySet()) {
			BlockPos next = pos.relative(arm.getKey());
			if (level.hasChunkAt(next)) {
				state = state.setValue(arm.getValue(), met && isOnCeiling(level.getBlockState(next)));
			}
		}
		return state;
	}

	private static boolean isOnCeiling(BlockState state) {
		return state.getBlock() instanceof ConduitBlock && state.getValue(ConduitBlock.FACING) == Direction.DOWN;
	}

	/** Whether a conduit beside it on the ceiling meets its upper end. */
	static boolean isMetOnCeiling(BlockState state) {
		return state.getBlock() instanceof HangingRodBlock && state.getValue(TOP) && !state.getValue(CONDUIT);
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
		Circuits.changed(level, pos);
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		Circuits.changed(level, pos);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return shapes.apply(state);
	}

	private static VoxelShape shape(BlockState state) {
		VoxelShape shape = box(7, 0, 7, 9, 16, 9);
		for (Map.Entry<Direction, BooleanProperty> arm : ARMS.entrySet()) {
			if (state.getValue(arm.getValue())) {
				shape = Shapes.or(shape, ConduitBlock.part(Direction.DOWN, arm.getKey(), 0, 8, 0, 1.5, 0.75));
			}
		}
		return shape;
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
		BlockState turned = state;
		for (Map.Entry<Direction, BooleanProperty> arm : ARMS.entrySet()) {
			turned = turned.setValue(ARMS.get(turn.apply(arm.getKey())), state.getValue(arm.getValue()));
		}
		return turned;
	}
}
