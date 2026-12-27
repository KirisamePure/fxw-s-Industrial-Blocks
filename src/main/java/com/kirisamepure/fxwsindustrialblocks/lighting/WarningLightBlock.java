package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.List;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;

/** Rotating beacon: two opposite beams that sweep over the walls. */
public final class WarningLightBlock extends SwitchedLampBlock {
	public static final MapCodec<WarningLightBlock> CODEC = simpleCodec(WarningLightBlock::new);
	public static final EnumProperty<WarningColor> COLOR = EnumProperty.create("color", WarningColor.class);
	public static final EnumProperty<WarningSpeed> SPEED = EnumProperty.create("speed", WarningSpeed.class);
	public static final double RANGE = 14;

	public WarningLightBlock(Properties properties) {
		super(properties, 5, 11);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(COLOR, WarningColor.ORANGE).setValue(SPEED, WarningSpeed.NORMAL)
				.setValue(POWER, LampPower.ON).setValue(LIT, true));
	}

	@Override
	protected MapCodec<WarningLightBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, COLOR, SPEED, POWER, LIT);
	}

	@Override
	public List<Property<?>> settings() {
		return List.of(POWER, COLOR, SPEED);
	}
}
