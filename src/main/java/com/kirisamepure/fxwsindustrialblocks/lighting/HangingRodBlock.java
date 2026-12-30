package com.kirisamepure.fxwsindustrialblocks.lighting;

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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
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
	private static final VoxelShape SHAPE = box(7, 0, 7, 9, 16, 9);

	public HangingRodBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(TOP, true).setValue(BOTTOM, true).setValue(CONDUIT, false));
	}

	@Override
	protected MapCodec<HangingRodBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(TOP, BOTTOM, CONDUIT);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return connect(defaultBlockState(), context.getLevel(), context.getClickedPos());
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		return connect(state, level, pos);
	}

	private BlockState connect(BlockState state, BlockGetter level, BlockPos pos) {
		BlockState above = level.getBlockState(pos.above());
		return state.setValue(TOP, !above.is(this)).setValue(BOTTOM, !level.getBlockState(pos.below()).is(this))
				.setValue(CONDUIT, above.getBlock() instanceof ConduitBlock && above.getValue(ConduitBlock.FACING) == Direction.DOWN);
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
		return SHAPE;
	}
}
