package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.List;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

/** Red light that warns aircraft of chimneys and towers. Seen from as far away as a lighthouse, all of them flash together. */
public final class ObstructionLightBlock extends SwitchedLampBlock {
	public static final MapCodec<ObstructionLightBlock> CODEC = simpleCodec(ObstructionLightBlock::new);
	public static final BooleanProperty FLASH = BooleanProperty.create("flash");
	public static final double RANGE = 7;
	/** Ticks from one flash to the next. */
	private static final double PERIOD = 40;

	public ObstructionLightBlock(Properties properties) {
		super(properties, 3, 10);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(FLASH, true).setValue(POWER, LampPower.ON).setValue(LIT, true));
	}

	@Override
	protected MapCodec<ObstructionLightBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, FLASH, POWER, LIT);
	}

	@Override
	public List<Property<?>> settings() {
		return List.of(POWER, FLASH);
	}

	/** From 0 to 1. Like a real lamp it glows up and dies down. */
	public static double brightness(BlockState state, double time) {
		if (!state.getValue(LIT)) {
			return 0;
		}
		return state.getValue(FLASH) ? Math.pow(0.5 - 0.5 * Math.cos(time % PERIOD / PERIOD * Math.PI * 2), 1.5) : 1;
	}

	@Nullable
	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level instanceof ServerLevel ? createTickerHelper(type, LightingBlocks.LAMP_BLOCK_ENTITY, LampBlockEntity::distantTick) : null;
	}
}
