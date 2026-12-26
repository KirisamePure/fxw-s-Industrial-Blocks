package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Real light where the cone of a lamp falls. Minecraft light spreads evenly from a block and at most 15 far, so
 * invisible light blocks are kept where the rays end. A position can belong to several lamps, the brightest counts.
 */
public final class LampLights {
	private static final Map<ServerLevel, LampLights> LEVELS = new WeakHashMap<>();
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
	private static final int MAX_RANGE_CHUNKS = 3;
	private static final int AROUND_SPACING = 8;
	private static final int AROUND_DEPTH = 64;

	private final Map<BlockPos, Map<BlockPos, Integer>> cellsByLamp = new HashMap<>();
	private final Map<BlockPos, Map<BlockPos, Integer>> lampsByCell = new HashMap<>();
	private final List<BlockPos> removed = new ArrayList<>();

	private LampLights() {
	}

	private static LampLights of(ServerLevel level) {
		return LEVELS.computeIfAbsent(level, key -> new LampLights());
	}

	static void register() {
		ServerTickEvents.END_WORLD_TICK.register(level -> {
			LampLights lights = LEVELS.get(level);
			if (lights != null) {
				lights.processRemoved(level);
			}
		});
	}

	/** Works out again what the lamp lights up. Also repairs light blocks that something else replaced. */
	static void refresh(ServerLevel level, LampBeam beam) {
		of(level).set(level, beam.lamp(), cells(level, beam));
	}

	/** Light on the ground and the water all around a lighthouse, however high it stands. */
	static void refreshAround(ServerLevel level, BlockPos lamp, boolean on) {
		Map<BlockPos, Integer> cells = new HashMap<>();
		for (int ring = 1; on && ring <= 4; ring++) {
			int count = ring * 6;
			for (int i = 0; i < count; i++) {
				double angle = Math.PI * 2 * i / count;
				Vec3 direction = new Vec3(Math.cos(angle), 0, Math.sin(angle));
				double distance = ring * AROUND_SPACING;
				LightTracer.Hit wall = LightTracer.trace(level, Vec3.atCenterOf(lamp), direction, distance);
				if (wall == null) {
					down(level, BlockPos.containing(Vec3.atCenterOf(lamp).add(direction.scale(distance))), ring < 3 ? 15 : 17 - ring, ring == 1, cells);
				}
			}
		}
		of(level).set(level, lamp, cells);
	}

	/** @param air also put lights into the air on the way down, for the tower */
	private static void down(ServerLevel level, BlockPos from, int light, boolean air, Map<BlockPos, Integer> cells) {
		BlockPos free = null;
		for (int i = 0; i < AROUND_DEPTH; i++) {
			BlockPos cell = from.below(i);
			if (!level.isLoaded(cell)) {
				return;
			}
			BlockState state = level.getBlockState(cell);
			if (state.isAir() || state.is(LightingBlocks.LAMP_LIGHT)) {
				free = cell;
				if (air && i % AROUND_SPACING == 0) {
					cells.put(cell, light);
				}
			} else if (!state.getFluidState().isEmpty() || !state.getCollisionShape(level, cell).isEmpty()) {
				if (free != null) {
					cells.put(free, light);
				}
				return;
			}
		}
	}

	/** The block entity is gone: either the lamp was removed or its chunk is unloaded. That is only known later. */
	static void lampGone(ServerLevel level, BlockPos lamp) {
		of(level).removed.add(lamp);
	}

	/** Light blocks can be left behind, e.g. by copying a building or by a lamp removed next to an unloaded chunk. */
	static boolean isOrphan(ServerLevel level, BlockPos cell) {
		if (of(level).lampsByCell.containsKey(cell)) {
			return false;
		}
		ChunkPos center = new ChunkPos(cell);
		// Lamps only claim their light while they tick, so be sure that all that could reach this block do.
		return ChunkPos.rangeClosed(center, MAX_RANGE_CHUNKS).allMatch(chunk -> level.shouldTickBlocksAt(chunk.toLong()));
	}

	private void processRemoved(ServerLevel level) {
		if (removed.isEmpty()) {
			return;
		}
		List<BlockPos> lamps = List.copyOf(removed);
		removed.clear();
		for (BlockPos lamp : lamps) {
			if (!level.isLoaded(lamp)) {
				// Unloaded: keep the light, forget who owns it until the lamp is back.
				Map<BlockPos, Integer> cells = cellsByLamp.remove(lamp);
				if (cells != null) {
					cells.keySet().forEach(cell -> disown(lamp, cell));
				}
			} else if (!(level.getBlockState(lamp).getBlock() instanceof LampBlock)) {
				set(level, lamp, Map.of());
			}
		}
	}

	private void set(ServerLevel level, BlockPos lamp, Map<BlockPos, Integer> cells) {
		Map<BlockPos, Integer> old = cells.isEmpty() ? cellsByLamp.remove(lamp) : cellsByLamp.put(lamp, cells);
		if (old != null) {
			for (BlockPos cell : old.keySet()) {
				if (!cells.containsKey(cell)) {
					disown(lamp, cell);
					update(level, cell);
				}
			}
		}
		cells.forEach((cell, light) -> {
			lampsByCell.computeIfAbsent(cell, key -> new HashMap<>()).put(lamp, light);
			update(level, cell);
		});
	}

	private void disown(BlockPos lamp, BlockPos cell) {
		Map<BlockPos, Integer> lamps = lampsByCell.get(cell);
		if (lamps != null && lamps.remove(lamp) != null && lamps.isEmpty()) {
			lampsByCell.remove(cell);
		}
	}

	private void update(ServerLevel level, BlockPos cell) {
		if (!level.isLoaded(cell)) {
			return;
		}
		BlockState current = level.getBlockState(cell);
		int light = lampsByCell.getOrDefault(cell, Map.of()).values().stream().mapToInt(Integer::intValue).max().orElse(0);
		if (light == 0) {
			if (current.is(LightingBlocks.LAMP_LIGHT)) {
				level.setBlock(cell, Blocks.AIR.defaultBlockState(), FLAGS);
			}
		} else if (current.isAir() || current.is(LightingBlocks.LAMP_LIGHT)) {
			BlockState wanted = LightingBlocks.LAMP_LIGHT.defaultBlockState().setValue(LampLightBlock.LEVEL, light);
			if (current != wanted) {
				level.setBlock(cell, wanted, FLAGS);
			}
		}
	}

	private static Map<BlockPos, Integer> cells(ServerLevel level, LampBeam beam) {
		Map<BlockPos, Integer> cells = new HashMap<>();
		ray(level, beam, 0, 0, beam.level(), 6, cells);
		// The further the light falls, the more rays are needed for an even light: about one for ten blocks of ground.
		LightTracer.Hit hit = LightTracer.trace(level, beam.origin(), beam.axis(), beam.range());
		double radius = (hit == null ? beam.range() : hit.distance()) * Math.tan(beam.halfAngle());
		int rays = Math.clamp((int) (Math.PI * radius * radius / 10), 12, 90);
		for (int i = 1; i <= rays; i++) {
			// Spread like the seeds of a sunflower
			double out = Math.sqrt((double) i / rays) * 0.9;
			double angle = i * 2.399963;
			ray(level, beam, Math.cos(angle) * out, Math.sin(angle) * out, out < 0.7 ? beam.level() : beam.level() - 2, 0, cells);
		}
		return cells;
	}

	/** @param spacing distance between lights in the air along the ray, 0 for none */
	private static void ray(ServerLevel level, LampBeam beam, double u, double v, int light, int spacing, Map<BlockPos, Integer> cells) {
		Vec3 direction = beam.direction(u, v);
		LightTracer.Hit hit = LightTracer.trace(level, beam.origin(), direction, beam.range());
		double end = hit == null ? beam.range() : hit.distance();
		if (hit != null) {
			// Dimmer far away. Plants may stand on the surface, then take the free block in front of them.
			int dimmed = Math.max(1, light - (int) Math.round(4 * end * end / (beam.range() * beam.range())));
			for (double back = 0.05; back < 3 && back < end; back += 0.7) {
				if (add(level, beam.origin().add(direction.scale(end - back)), dimmed, cells)) {
					break;
				}
			}
		}
		if (spacing > 0) {
			for (double along = spacing; along < end - 3; along += spacing) {
				add(level, beam.origin().add(direction.scale(along)), light - 2, cells);
			}
		}
	}

	private static boolean add(ServerLevel level, Vec3 at, int light, Map<BlockPos, Integer> cells) {
		BlockPos cell = BlockPos.containing(at);
		BlockState state = level.getBlockState(cell);
		if (level.isOutsideBuildHeight(cell) || !state.isAir() && !state.is(LightingBlocks.LAMP_LIGHT)) {
			return false;
		}
		cells.merge(cell, light, Math::max);
		return true;
	}
}
