package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class LampBlockEntity extends BlockEntity {
	private static final int REFRESH_INTERVAL = 20;

	private LampBeam lit;

	public LampBlockEntity(BlockPos pos, BlockState state) {
		super(LightingBlocks.LAMP_BLOCK_ENTITY, pos, state);
	}

	static void serverTick(Level level, BlockPos pos, BlockState state, LampBlockEntity lamp) {
		LampBeam beam = ((LampBlock) state.getBlock()).beam(state, pos);
		if (!beam.equals(lamp.lit) || Math.floorMod(level.getGameTime() + pos.hashCode(), REFRESH_INTERVAL) == 0) {
			lamp.lit = beam;
			LampLights.refresh((ServerLevel) level, beam);
		}
	}

	@Override
	public void setRemoved() {
		super.setRemoved();
		if (level instanceof ServerLevel serverLevel) {
			LampLights.lampGone(serverLevel, worldPosition);
		}
	}
}
