package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Tubes, panels and switches that are joined by conduits and hanging rods. They are only looked for when a switch is
 * used or a part is built, removed or loaded, so a circuit that is left alone costs nothing.
 */
final class Circuits {
	/** Of blocks in one circuit. */
	private static final int LIMIT = 16384;
	private static final Direction[] SIDES = Direction.values();
	private static final Map<ServerLevel, LongOpenHashSet> CHANGED = new HashMap<>();

	/** @param whole whether all of it is loaded */
	private record Circuit(List<BlockPos> lamps, List<BlockPos> switches, List<BlockPos> rods, boolean whole) {
	}

	private Circuits() {
	}

	static void register() {
		ServerTickEvents.END_WORLD_TICK.register(Circuits::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> CHANGED.clear());
		// A switch may have been used while a part of its circuit was not loaded.
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((blockEntity, level) -> {
			if (blockEntity instanceof SwitchBlockEntity || blockEntity.getBlockState().getBlock() instanceof LedTubeBlock) {
				changed(level, blockEntity.getBlockPos());
			}
		});
	}

	/** Something was built or removed here that may be a part of a circuit. Looked at once the world has settled. */
	static void changed(Level level, BlockPos pos) {
		if (level instanceof ServerLevel serverLevel) {
			CHANGED.computeIfAbsent(serverLevel, unused -> new LongOpenHashSet()).add(pos.asLong());
		}
	}

	private static void tick(ServerLevel level) {
		LongOpenHashSet changed = CHANGED.remove(level);
		if (changed == null) {
			return;
		}
		LongOpenHashSet seen = new LongOpenHashSet();
		for (LongIterator iterator = changed.iterator(); iterator.hasNext(); ) {
			BlockPos pos = BlockPos.of(iterator.nextLong());
			settle(level, pos, seen);
			for (Direction side : SIDES) {
				settle(level, pos.relative(side), seen);
			}
		}
	}

	/** The switch that was used last decides. Without any switch lamps are on. */
	private static void settle(ServerLevel level, BlockPos start, LongOpenHashSet seen) {
		if (seen.contains(start.asLong()) || !level.isLoaded(start) || !isPart(level.getBlockState(start))) {
			return;
		}
		Circuit circuit = find(level, start, seen);
		// Those from before version 1.0.20 do not know the conduits beside them.
		for (BlockPos pos : circuit.rods) {
			BlockState state = level.getBlockState(pos);
			BlockState met = HangingRodBlock.meet(state, level, pos);
			if (met != state) {
				level.setBlock(pos, met, Block.UPDATE_CLIENTS);
			}
		}
		boolean on = true;
		long last = -1;
		for (BlockPos pos : circuit.switches) {
			if (level.getBlockEntity(pos) instanceof SwitchBlockEntity entity && entity.used() > last) {
				last = entity.used();
				on = level.getBlockState(pos).getValue(SwitchBlock.ON);
			}
		}
		if (!circuit.switches.isEmpty() || circuit.whole) {
			set(level, circuit, on);
		}
	}

	/** Turns all lamps that are joined to a switch on or off, and all other switches with them. */
	static void set(ServerLevel level, BlockPos start, boolean on) {
		set(level, find(level, start, new LongOpenHashSet()), on);
	}

	private static void set(ServerLevel level, Circuit circuit, boolean on) {
		for (BlockPos pos : circuit.lamps) {
			BlockState state = level.getBlockState(pos);
			if (!state.getValue(LedTubeBlock.FLICKER) && state.getValue(LedTubeBlock.LIT) != on) {
				level.setBlock(pos, state.setValue(LedTubeBlock.LIT, on), Block.UPDATE_CLIENTS);
			}
		}
		for (BlockPos pos : circuit.switches) {
			BlockState state = level.getBlockState(pos);
			if (state.getValue(SwitchBlock.ON) != on) {
				level.setBlock(pos, state.setValue(SwitchBlock.ON, on), Block.UPDATE_CLIENTS);
			}
		}
	}

	private static Circuit find(ServerLevel level, BlockPos start, LongOpenHashSet seen) {
		List<BlockPos> lamps = new ArrayList<>();
		List<BlockPos> switches = new ArrayList<>();
		List<BlockPos> rods = new ArrayList<>();
		boolean whole = true;
		int count = 1;
		LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
		queue.enqueue(start.asLong());
		seen.add(start.asLong());
		while (!queue.isEmpty()) {
			BlockPos pos = BlockPos.of(queue.dequeueLong());
			BlockState state = level.getBlockState(pos);
			if (state.getBlock() instanceof LedTubeBlock) {
				lamps.add(pos);
			} else if (state.getBlock() instanceof SwitchBlock) {
				switches.add(pos);
			} else if (state.getBlock() instanceof HangingRodBlock) {
				rods.add(pos);
			}
			for (Direction side : SIDES) {
				BlockPos next = pos.relative(side);
				if (seen.contains(next.asLong())) {
					continue;
				}
				if (!level.isLoaded(next)) {
					whole = false;
					continue;
				}
				BlockState other = level.getBlockState(next);
				if (!isPart(other) || !reaches(state, side, other) && !reaches(other, side.getOpposite(), state)) {
					continue;
				}
				if (count == LIMIT) {
					whole = false;
					continue;
				}
				count++;
				seen.add(next.asLong());
				queue.enqueue(next.asLong());
			}
		}
		return new Circuit(lamps, switches, rods, whole);
	}

	private static boolean isPart(BlockState state) {
		Block block = state.getBlock();
		return block instanceof ConduitBlock || block instanceof HangingRodBlock || block instanceof LedTubeBlock || block instanceof SwitchBlock;
	}

	/** Whether the first one is joined to the second, that is on this side of it. Asked for both of them. */
	private static boolean reaches(BlockState state, Direction side, BlockState other) {
		if (state.getBlock() instanceof HangingRodBlock) {
			return side.getAxis().isVertical() && other.getBlock() instanceof HangingRodBlock
					|| side == Direction.DOWN && other.getBlock() instanceof LedTubeBlock && other.getValue(LedTubeBlock.FACING) == Direction.DOWN;
		}
		Direction facing = state.getValue(ConduitBlock.FACING);
		boolean beside = side.getAxis() != facing.getAxis();
		if (state.getBlock() instanceof LedTubeBlock) {
			// The next one in the row
			return other.getBlock() instanceof LedTubeBlock && other.getValue(ConduitBlock.FACING) == facing
					&& side.getAxis() == LedTubeBlock.axis(state) && side.getAxis() == LedTubeBlock.axis(other);
		}
		if (state.getBlock() instanceof SwitchBlock) {
			return beside && SwitchBlock.isJoined(other, facing, side);
		}
		if (other.getBlock() instanceof HangingRodBlock) {
			return beside ? facing == Direction.DOWN && HangingRodBlock.isMetOnCeiling(other)
					: side.getAxis().isVertical() && (side == Direction.DOWN || facing == Direction.DOWN);
		}
		if (!beside) {
			return false;
		}
		if (other.getBlock() instanceof LedTubeBlock) {
			// One that passes the long side of a lamp has nothing to do with it.
			return other.getValue(ConduitBlock.FACING) == facing && ConduitBlock.arm(state, side) != ConduitArm.NONE;
		}
		return other.getValue(ConduitBlock.FACING) == facing || other.getValue(ConduitBlock.FACING) == side.getOpposite();
	}
}
