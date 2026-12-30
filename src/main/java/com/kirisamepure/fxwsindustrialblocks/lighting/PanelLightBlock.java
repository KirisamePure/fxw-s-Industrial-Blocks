package com.kirisamepure.fxwsindustrialblocks.lighting;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Flat rectangular light, as in offices and schools. It is mounted and set like a tube, but wider and softer. */
public final class PanelLightBlock extends LedTubeBlock {
	public static final MapCodec<PanelLightBlock> CODEC = simpleCodec(PanelLightBlock::new);

	public PanelLightBlock(Properties properties) {
		super(properties, 4, 2);
	}

	@Override
	protected MapCodec<PanelLightBlock> codec() {
		return CODEC;
	}

	@Override
	public LampBeam beam(BlockState state, BlockPos pos) {
		return beam(state, pos, 78, 11);
	}

	@Override
	public float strength(BlockState state) {
		return super.strength(state) * 1.1F;
	}
}
