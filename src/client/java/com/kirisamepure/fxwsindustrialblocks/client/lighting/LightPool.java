package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import com.kirisamepure.fxwsindustrialblocks.lighting.LampBeam;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightTracer;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightTracer.Hit;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The block faces one lamp shines on, and how bright each of their corners is. */
final class LightPool {
	private static final int GRID = 26;
	private static final int MAX_FACES = 8000;
	private static final double MIN_BRIGHTNESS = 0.01;

	record Face(BlockPos pos, Direction side, AABB box) {
		Vec3[] corners() {
			double x0 = pos.getX() + box.minX;
			double y0 = pos.getY() + box.minY;
			double z0 = pos.getZ() + box.minZ;
			double x1 = pos.getX() + box.maxX;
			double y1 = pos.getY() + box.maxY;
			double z1 = pos.getZ() + box.maxZ;
			return switch (side) {
				case DOWN -> corners(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
				case UP -> corners(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
				case NORTH -> corners(x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
				case SOUTH -> corners(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
				case WEST -> corners(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
				case EAST -> corners(x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
			};
		}

		private static Vec3[] corners(double... c) {
			return new Vec3[] {new Vec3(c[0], c[1], c[2]), new Vec3(c[3], c[4], c[5]), new Vec3(c[6], c[7], c[8]), new Vec3(c[9], c[10], c[11])};
		}

		private Vec3 center() {
			Vec3[] corners = corners();
			return corners[0].add(corners[2]).scale(0.5);
		}
	}

	/** What is drawn: a face of a cube, or a quad of a block with another shape. */
	record Surface(BlockPos pos, Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
		Vec3[] corners() {
			return new Vec3[] {a, b, c, d};
		}
	}

	/** @param sky sky light in front of the face, 0 to 15: in daylight a lamp is hardly noticed */
	record Lit(float a, float b, float c, float d, int sky) {
	}

	private final ClientLevel level;
	private final LampBeam beam;
	private final Map<Surface, Lit> pool = new LinkedHashMap<>();
	private final Set<Face> found = new HashSet<>();
	private final ArrayDeque<Face> open = new ArrayDeque<>();
	private final Map<BlockPos, Boolean> modelled = new HashMap<>();

	private LightPool(ClientLevel level, LampBeam beam) {
		this.level = level;
		this.beam = beam;
	}

	/** Finds surfaces with a coarse grid of rays, then follows each surface from block to block. */
	static Map<Surface, Lit> trace(ClientLevel level, LampBeam beam) {
		return new LightPool(level, beam).trace();
	}

	private Map<Surface, Lit> trace() {
		for (int i = 0; i < GRID; i++) {
			for (int j = 0; j < GRID; j++) {
				double u = (i + 0.5) / GRID * 2 - 1;
				double v = (j + 0.5) / GRID * 2 - 1;
				if (u * u + v * v < 1) {
					visit(beam.direction(u, v));
				}
			}
		}
		while (!open.isEmpty() && found.size() < MAX_FACES) {
			Face face = open.poll();
			Vec3 center = face.center();
			for (Direction direction : Direction.values()) {
				if (direction.getAxis() != face.side.getAxis() && !found.contains(new Face(face.pos.relative(direction), face.side, face.box))) {
					Vec3 next = center.add(Vec3.atLowerCornerOf(direction.getUnitVec3i()));
					if (beam.brightness(next, normal(face.side)) > MIN_BRIGHTNESS) {
						visit(next.subtract(beam.origin()).normalize());
					}
				}
			}
		}
		return pool;
	}

	private static Vec3 normal(Direction side) {
		return Vec3.atLowerCornerOf(side.getUnitVec3i());
	}

	private void visit(Vec3 direction) {
		Hit hit = LightTracer.trace(level, beam.origin(), direction, beam.range());
		if (hit == null) {
			return;
		}
		Face face = new Face(hit.pos(), hit.side(), hit.box());
		if (!found.add(face)) {
			return;
		}
		open.add(face);
		if (BlockQuads.needed(level, hit) && modelled.computeIfAbsent(face.pos, this::model)) {
			return;
		}
		add(face.pos, face.corners(), normal(face.side), level.getBrightness(LightLayer.SKY, face.pos.relative(face.side)));
	}

	/** @return false if the block has no model in the chunk, such as a chest */
	private boolean model(BlockPos pos) {
		if (BlockQuads.of(level, pos).isEmpty()) {
			return false;
		}
		int sky = level.getBrightness(LightLayer.SKY, pos);
		for (Direction side : Direction.values()) {
			sky = Math.max(sky, level.getBrightness(LightLayer.SKY, pos.relative(side)));
		}
		for (BlockQuads.Quad quad : BlockQuads.lit(level, pos, beam.origin(), false)) {
			add(pos, quad.corners(), quad.normal(), sky);
		}
		return true;
	}

	private void add(BlockPos pos, Vec3[] corners, Vec3 normal, int sky) {
		pool.put(new Surface(pos, corners[0], corners[1], corners[2], corners[3]), new Lit((float) beam.brightness(corners[0], normal),
				(float) beam.brightness(corners[1], normal), (float) beam.brightness(corners[2], normal), (float) beam.brightness(corners[3], normal), sky));
	}
}
