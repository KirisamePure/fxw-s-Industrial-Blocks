package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.List;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;

/** Small lamp behind a cage, for corridors and mines. */
public final class ExplosionProofLightBlock extends MountedLampBlock {
	public static final MapCodec<ExplosionProofLightBlock> CODEC = simpleCodec(ExplosionProofLightBlock::new);
	public static final EnumProperty<LedColor> COLOR = LedTubeBlock.COLOR;
	public static final IntegerProperty BRIGHTNESS = LedTubeBlock.BRIGHTNESS;

	public ExplosionProofLightBlock(Properties properties) {
		super(properties, 4, 11);
		registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(COLOR, LedColor.WARM).setValue(BRIGHTNESS, 11));
	}

	@Override
	protected MapCodec<ExplosionProofLightBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, COLOR, BRIGHTNESS);
	}

	@Override
	public List<Property<?>> settings() {
		return List.of(BRIGHTNESS, COLOR);
	}

	/** Next to another one it gets the same settings. */
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockState state = super.getStateForPlacement(context);
		for (Direction side : Direction.values()) {
			BlockState neighbor = context.getLevel().getBlockState(context.getClickedPos().relative(side));
			if (neighbor.is(this)) {
				return state.setValue(COLOR, neighbor.getValue(COLOR)).setValue(BRIGHTNESS, neighbor.getValue(BRIGHTNESS));
			}
		}
		return state;
	}

	@Override
	public LampBeam beam(BlockState state, BlockPos pos) {
		Direction facing = state.getValue(FACING);
		int down = facing == Direction.DOWN ? 90 : facing == Direction.UP ? -90 : 0;
		return LampBeam.of(pos, facing.getAxis().isHorizontal() ? facing : Direction.NORTH, Vec3.ZERO, down, 75, 8, 0);
	}

	@Override
	public LampStyle style(BlockState state) {
		return state.getValue(COLOR).style();
	}

	@Override
	public float strength(BlockState state) {
		return state.getValue(BRIGHTNESS) / 15.0F * 0.5F;
	}
}
