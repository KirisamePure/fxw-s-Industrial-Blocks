package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.List;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Two opposite beams, hundreds of blocks long, that turn. Moving block light over such a distance would be far too
 * slow, so the client alone lights up what the beams meet. Around the lamp there is real light, see {@link LampLights}.
 */
public final class LighthouseBlock extends LampBlock {
	public static final MapCodec<LighthouseBlock> CODEC = simpleCodec(LighthouseBlock::new);
	public static final BooleanProperty ON = BooleanProperty.create("on");
	/** Turns per minute. */
	public static final IntegerProperty SPEED = IntegerProperty.create("speed", 0, 20);
	/** Degrees below the horizon, to reach something lower than the lamp. */
	public static final IntegerProperty TILT = IntegerProperty.create("tilt", 0, 10);
	public static final double RANGE = 512;
	private static final VoxelShape SHAPE = Shapes.or(box(3, 0, 3, 13, 3, 13), box(4, 3, 4, 12, 16, 12));

	public LighthouseBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ON, true).setValue(SPEED, 2).setValue(TILT, 0));
	}

	@Override
	protected MapCodec<LighthouseBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, ON, SPEED, TILT);
	}

	@Override
	public List<Property<?>> settings() {
		return List.of(ON, SPEED, TILT);
	}

	@Nullable
	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level instanceof ServerLevel ? createTickerHelper(type, LightingBlocks.LAMP_BLOCK_ENTITY, LampBlockEntity::lighthouseTick) : null;
	}

	/** Degrees per tick. */
	public static double turn(BlockState state) {
		return state.getValue(SPEED) * 360 / 1200.0;
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}
}
