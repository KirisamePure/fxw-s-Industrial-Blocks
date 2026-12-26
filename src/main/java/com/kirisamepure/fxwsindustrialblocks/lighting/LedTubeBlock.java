package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.List;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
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

/** Tube light for ceilings and walls. A faulty one goes on and off at random, together with its real light. */
public final class LedTubeBlock extends LampBlock {
	public static final MapCodec<LedTubeBlock> CODEC = simpleCodec(LedTubeBlock::new);
	/** Where the light goes, away from the surface it is mounted on. */
	public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;
	/** The tube runs along x on a ceiling or floor and level on a wall; turned along z, or upright. */
	public static final BooleanProperty TURNED = BooleanProperty.create("turned");
	public static final EnumProperty<LedColor> COLOR = EnumProperty.create("color", LedColor.class);
	public static final IntegerProperty BRIGHTNESS = IntegerProperty.create("brightness", 0, 15);
	public static final BooleanProperty FLICKER = BooleanProperty.create("flicker");
	public static final BooleanProperty LIT = BlockStateProperties.LIT;

	public LedTubeBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.DOWN).setValue(TURNED, false).setValue(COLOR, LedColor.COOL)
				.setValue(BRIGHTNESS, 15).setValue(FLICKER, false).setValue(LIT, true));
	}

	@Override
	protected MapCodec<LedTubeBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, TURNED, COLOR, BRIGHTNESS, FLICKER, LIT);
	}

	@Override
	public List<Property<?>> settings() {
		return List.of(BRIGHTNESS, COLOR, FLICKER, TURNED);
	}

	@Override
	public LampBeam beam(BlockState state, BlockPos pos) {
		Direction facing = state.getValue(FACING);
		int down = facing == Direction.DOWN ? 90 : facing == Direction.UP ? -90 : 0;
		return LampBeam.of(pos, facing.getAxis().isHorizontal() ? facing : Direction.NORTH, new Vec3(0, down == 0 ? 0 : 0.3 * Integer.signum(down), down == 0 ? -0.3 : 0), down, 72, 10, 0);
	}

	@Override
	public LampStyle style(BlockState state) {
		return state.getValue(COLOR).style();
	}

	@Override
	public float strength(BlockState state) {
		return state.getValue(LIT) ? state.getValue(BRIGHTNESS) / 15.0F * 0.5F : 0;
	}

	@Override
	public boolean isFloodlight() {
		return false;
	}

	static int light(BlockState state) {
		return state.getValue(LIT) ? state.getValue(BRIGHTNESS) : 0;
	}

	/** Next to another tube it continues the row with the same settings, otherwise a tube on a ceiling runs along the view. */
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction side = context.getClickedFace();
		BlockState clicked = context.getLevel().getBlockState(context.getClickedPos().relative(side.getOpposite()));
		if (clicked.is(this)) {
			return clicked.setValue(LIT, true);
		}
		return defaultBlockState().setValue(FACING, side).setValue(TURNED, side.getAxis().isVertical() && context.getHorizontalDirection().getAxis() == Direction.Axis.Z);
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
		if (state.getValue(FLICKER) || !state.getValue(LIT)) {
			keepFlickering(level, pos);
		}
	}

	private void keepFlickering(Level level, BlockPos pos) {
		if (!level.getBlockTicks().hasScheduledTick(pos, this)) {
			level.scheduleTick(pos, this, 1 + level.getRandom().nextInt(20));
		}
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		boolean lit = !state.getValue(FLICKER) || !state.getValue(LIT);
		if (state.getValue(FLICKER)) {
			level.scheduleTick(pos, this, nextFlicker(lit, random));
		}
		if (lit != state.getValue(LIT)) {
			level.setBlock(pos, state.setValue(LIT, lit), Block.UPDATE_CLIENTS);
		}
	}

	/** Mostly steady, then a burst of short blinks, now and then a longer failure. */
	private static int nextFlicker(boolean lit, RandomSource random) {
		if (lit) {
			return random.nextFloat() < 0.6F ? 1 + random.nextInt(4) : 15 + random.nextInt(100);
		}
		return random.nextFloat() < 0.08F ? 10 + random.nextInt(30) : 1 + random.nextInt(3);
	}

	/** Copied without its scheduled tick, e.g. by /clone: starts again. */
	@Override
	protected boolean isRandomlyTicking(BlockState state) {
		return state.getValue(FLICKER) || !state.getValue(LIT);
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		keepFlickering(level, pos);
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		Direction facing = state.getValue(FACING);
		boolean quarter = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
		return state.setValue(FACING, rotation.rotate(facing)).setValue(TURNED, state.getValue(TURNED) ^ (quarter && facing.getAxis().isVertical()));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		boolean turned = state.getValue(TURNED);
		Direction facing = state.getValue(FACING);
		return switch (facing) {
			case UP -> turned ? box(6, 0, 0, 10, 3, 16) : box(0, 0, 6, 16, 3, 10);
			case DOWN -> turned ? box(6, 13, 0, 10, 16, 16) : box(0, 13, 6, 16, 16, 10);
			case NORTH -> turned ? box(6, 0, 13, 10, 16, 16) : box(0, 6, 13, 16, 10, 16);
			case SOUTH -> turned ? box(6, 0, 0, 10, 16, 3) : box(0, 6, 0, 16, 10, 3);
			case WEST -> turned ? box(13, 0, 6, 16, 16, 10) : box(13, 6, 0, 16, 10, 16);
			case EAST -> turned ? box(0, 0, 6, 3, 16, 10) : box(0, 6, 0, 3, 10, 16);
		};
	}
}
