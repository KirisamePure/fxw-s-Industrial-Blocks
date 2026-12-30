package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.List;
import java.util.function.Function;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Turns the lamps on and off that are joined to it by conduits, see {@link Circuits}. Has nothing to do with redstone. */
public final class SwitchBlock extends BaseEntityBlock {
	public static final MapCodec<SwitchBlock> CODEC = simpleCodec(SwitchBlock::new);
	/** Away from the surface it is mounted on. */
	public static final EnumProperty<Direction> FACING = ConduitBlock.FACING;
	public static final BooleanProperty ON = BooleanProperty.create("on");
	/** Whether there is a conduit on its sides, in the same order as those of {@link ConduitBlock#ARMS}. */
	public static final List<BooleanProperty> ARMS = List.of(BooleanProperty.create("first"), BooleanProperty.create("second"), BooleanProperty.create("third"), BooleanProperty.create("fourth"));

	private final Function<BlockState, VoxelShape> shapes;

	public SwitchBlock(Properties properties) {
		super(properties);
		BlockState state = stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ON, true);
		for (BooleanProperty arm : ARMS) {
			state = state.setValue(arm, false);
		}
		registerDefaultState(state);
		shapes = getShapeForEachState(SwitchBlock::shape);
	}

	@Override
	protected MapCodec<SwitchBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, ON);
		ARMS.forEach(builder::add);
	}

	/** On the surface that was clicked, or on that of the conduit whose end was clicked. */
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction side = context.getClickedFace();
		Direction facing = ConduitBlock.continued(context.getLevel().getBlockState(context.getClickedPos().relative(side.getOpposite())), side);
		return connect(defaultBlockState().setValue(FACING, facing == null ? side : facing), context.getLevel(), context.getClickedPos());
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighborPos, BlockState neighbor, RandomSource random) {
		return connect(state, level, pos);
	}

	private static BlockState connect(BlockState state, BlockGetter level, BlockPos pos) {
		Direction facing = state.getValue(FACING);
		for (int i = 0; i < 4; i++) {
			Direction side = ConduitBlock.side(facing, i);
			state = state.setValue(ARMS.get(i), isJoined(level.getBlockState(pos.relative(side)), facing, side));
		}
		return state;
	}

	/** Whether a block on this side is a conduit on the same surface, or one that comes around the corner. */
	static boolean isJoined(BlockState next, Direction facing, Direction side) {
		return next.getBlock() instanceof ConduitBlock && (next.getValue(FACING) == facing || next.getValue(FACING) == side.getOpposite());
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
		if (!oldState.is(this) || oldState.setValue(ON, state.getValue(ON)) != state) {
			Circuits.changed(level, pos);
		}
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		Circuits.changed(level, pos);
	}

	/** With a conduit in hand the player wants to build on. */
	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (stack.getItem() instanceof BlockItem item && item.getBlock() instanceof ConduitBlock) {
			return InteractionResult.PASS;
		}
		return super.useItemOn(stack, state, level, pos, player, hand, hit);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level instanceof ServerLevel serverLevel) {
			boolean on = !state.getValue(ON);
			if (level.getBlockEntity(pos) instanceof SwitchBlockEntity entity) {
				entity.use(level.getGameTime());
			}
			Circuits.set(serverLevel, pos, on);
			level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3F, on ? 0.9F : 0.8F);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new SwitchBlockEntity(pos, state);
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.MODEL;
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
				if (turn.apply(ConduitBlock.side(before, from)) == ConduitBlock.side(after, to)) {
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
		VoxelShape shape = ConduitBlock.part(facing, ConduitBlock.side(facing, 0), -4, 4, 0, 2.5, 4);
		for (int i = 0; i < 4; i++) {
			if (state.getValue(ARMS.get(i))) {
				shape = Shapes.or(shape, ConduitBlock.part(facing, ConduitBlock.side(facing, i), 4, 8, 0, 1.5, 0.75));
			}
		}
		return shape;
	}
}
