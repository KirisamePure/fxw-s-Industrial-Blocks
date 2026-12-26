package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;

import com.kirisamepure.fxwsindustrialblocks.lighting.LampBeam;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightTracer;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightTracer.Hit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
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

	/** @param sky sky light in front of the face, 0 to 15: in daylight a lamp is hardly noticed */
	record Lit(float a, float b, float c, float d, int sky) {
	}

	private LightPool() {
	}

	/** Finds surfaces with a coarse grid of rays, then follows each surface from block to block. */
	static Map<Face, Lit> trace(Level level, LampBeam beam) {
		Map<Face, Lit> pool = new LinkedHashMap<>();
		ArrayDeque<Face> open = new ArrayDeque<>();
		for (int i = 0; i < GRID; i++) {
			for (int j = 0; j < GRID; j++) {
				double u = (i + 0.5) / GRID * 2 - 1;
				double v = (j + 0.5) / GRID * 2 - 1;
				if (u * u + v * v < 1) {
					visit(level, beam, beam.direction(u, v), pool, open);
				}
			}
		}
		while (!open.isEmpty() && pool.size() < MAX_FACES) {
			Face face = open.poll();
			Vec3 center = face.center();
			for (Direction direction : Direction.values()) {
				if (direction.getAxis() != face.side.getAxis() && !pool.containsKey(new Face(face.pos.relative(direction), face.side, face.box))) {
					Vec3 next = center.add(Vec3.atLowerCornerOf(direction.getUnitVec3i()));
					if (beam.brightness(next, normal(face.side)) > MIN_BRIGHTNESS) {
						visit(level, beam, next.subtract(beam.origin()).normalize(), pool, open);
					}
				}
			}
		}
		return pool;
	}

	private static Vec3 normal(Direction side) {
		return Vec3.atLowerCornerOf(side.getUnitVec3i());
	}

	private static void visit(Level level, LampBeam beam, Vec3 direction, Map<Face, Lit> pool, ArrayDeque<Face> open) {
		Hit hit = LightTracer.trace(level, beam.origin(), direction, beam.range());
		if (hit == null) {
			return;
		}
		Face face = new Face(hit.pos(), hit.side(), hit.box());
		if (pool.containsKey(face)) {
			return;
		}
		Vec3 normal = normal(face.side);
		Vec3[] corners = face.corners();
		pool.put(face, new Lit((float) beam.brightness(corners[0], normal), (float) beam.brightness(corners[1], normal),
				(float) beam.brightness(corners[2], normal), (float) beam.brightness(corners[3], normal),
				level.getBrightness(LightLayer.SKY, face.pos.relative(face.side))));
		open.add(face);
	}
}
