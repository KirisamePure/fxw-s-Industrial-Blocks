package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class LampBlockEntity extends BlockEntity {
	private static final int REFRESH_INTERVAL = 20;

	private LampBeam lit;
	private boolean litAround;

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

	static void lighthouseTick(Level level, BlockPos pos, BlockState state, LampBlockEntity lamp) {
		ServerLevel serverLevel = (ServerLevel) level;
		Lighthouses.update(serverLevel, pos, state);
		boolean on = state.getValue(LighthouseBlock.ON);
		if (on != lamp.litAround || on && Math.floorMod(level.getGameTime() + pos.hashCode(), REFRESH_INTERVAL) == 0) {
			lamp.litAround = on;
			LampLights.refreshAround(serverLevel, pos, on);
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
