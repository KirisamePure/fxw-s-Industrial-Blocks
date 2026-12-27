package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.List;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

/** Not a lamp, but set up like one: steam or smoke, drawn by the client alone. */
public final class ExhaustVentBlock extends SwitchedLampBlock {
	public static final MapCodec<ExhaustVentBlock> CODEC = simpleCodec(ExhaustVentBlock::new);
	public static final EnumProperty<SmokeKind> KIND = EnumProperty.create("kind", SmokeKind.class);
	public static final EnumProperty<SmokeSize> SIZE = EnumProperty.create("size", SmokeSize.class);
	public static final IntegerProperty DENSITY = IntegerProperty.create("density", 1, 5);

	public ExhaustVentBlock(Properties properties) {
		super(properties, 5, 16);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(KIND, SmokeKind.STEAM).setValue(SIZE, SmokeSize.MEDIUM).setValue(DENSITY, 3)
				.setValue(POWER, LampPower.ON).setValue(LIT, true));
	}

	@Override
	protected MapCodec<ExhaustVentBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, KIND, SIZE, DENSITY, POWER, LIT);
	}

	@Override
	public List<Property<?>> settings() {
		return List.of(POWER, KIND, DENSITY, SIZE);
	}
}
