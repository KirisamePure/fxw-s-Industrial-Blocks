package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class LampBlockEntity extends BlockEntity {
	private static final int REFRESH_INTERVAL = 20;

	/** In case a change was missed */
	private static final int FULL_REFRESH_INTERVAL = 600;

	private LampBeam lit;
	private BlockState told;
	private long refreshed;
	private long ticked;
	private boolean litAround;
	/** Has no light in the world, and that is known. */
	private boolean dark;

	public LampBlockEntity(BlockPos pos, BlockState state) {
		super(LightingBlocks.LAMP_BLOCK_ENTITY, pos, state);
	}

	static void serverTick(Level level, BlockPos pos, BlockState state, LampBlockEntity lamp) {
		LampBeam beam = ((LampBlock) state.getBlock()).beam(state, pos);
		if (beam == null) {
			if (!lamp.dark) {
				lamp.dark = true;
				lamp.lit = null;
				LampLights.clear((ServerLevel) level, pos);
			}
			return;
		}
		lamp.dark = false;
		long time = level.getGameTime();
		// After a pause nobody remembers what changed meanwhile.
		boolean paused = time - lamp.ticked > REFRESH_INTERVAL;
		lamp.ticked = time;
		if (paused || !beam.equals(lamp.lit) || Math.floorMod(time + pos.hashCode(), REFRESH_INTERVAL) == 0
				&& (time - lamp.refreshed >= FULL_REFRESH_INTERVAL || LampLights.changedSince((ServerLevel) level, beam, lamp.refreshed))) {
			lamp.lit = beam;
			lamp.refreshed = time;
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

	/** A light that is seen from far away. */
	static void distantTick(Level level, BlockPos pos, BlockState state, LampBlockEntity lamp) {
		if (state != lamp.told || Math.floorMod(level.getGameTime() + pos.hashCode(), REFRESH_INTERVAL) == 0) {
			lamp.told = state;
			Lighthouses.update((ServerLevel) level, pos, state);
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
