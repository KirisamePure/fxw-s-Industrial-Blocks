package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** The cone of light of one lamp, in world coordinates. */
public record LampBeam(BlockPos lamp, Vec3 origin, Vec3 axis, Vec3 right, Vec3 up, double halfAngle, double range, int level) {
	/** @param origin relative to the centre of the block, for a lamp that faces south (positive z) */
	public static LampBeam of(BlockPos lamp, Direction facing, Vec3 origin, double degreesDown, double halfAngleDegrees, double range, int level) {
		Vec3 forward = Vec3.atLowerCornerOf(facing.getUnitVec3i());
		Vec3 right = Vec3.atLowerCornerOf(facing.getClockWise().getUnitVec3i());
		double tilt = Math.toRadians(degreesDown);
		Vec3 axis = forward.scale(Math.cos(tilt)).add(0, -Math.sin(tilt), 0);
		Vec3 up = forward.scale(Math.sin(tilt)).add(0, Math.cos(tilt), 0);
		Vec3 start = Vec3.atCenterOf(lamp).add(forward.scale(origin.z)).add(right.scale(origin.x)).add(0, origin.y, 0);
		return new LampBeam(lamp, start, axis, right, up, Math.toRadians(halfAngleDegrees), range, level);
	}

	/** A lamp that shines to all sides. */
	public static LampBeam allAround(BlockPos lamp, Vec3 origin, double range) {
		return new LampBeam(lamp, origin, new Vec3(0, -1, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1), Math.PI, range, 0);
	}

	public boolean isAllAround() {
		return halfAngle >= Math.PI;
	}

	/** Direction of the ray through a point of the unit disc across the cone. */
	public Vec3 direction(double u, double v) {
		if (isAllAround()) {
			// Equal parts of the disc become equal parts of the sphere.
			double square = Math.min(1, u * u + v * v);
			double side = 2 * Math.sqrt(1 - square);
			return axis.scale(1 - 2 * square).add(right.scale(u * side)).add(up.scale(v * side)).normalize();
		}
		double spread = Math.tan(halfAngle);
		return axis.add(right.scale(u * spread)).add(up.scale(v * spread)).normalize();
	}

	/** Brightness from 0 to 1 at a point of a surface: soft towards the edge of the cone and with distance. */
	public double brightness(Vec3 point, Vec3 normal) {
		Vec3 ray = point.subtract(origin);
		double distance = ray.length();
		if (distance < 1.0E-3 || distance >= range) {
			return 0;
		}
		double angle = Math.acos(Math.clamp(ray.dot(axis) / distance, -1, 1)) / halfAngle;
		double facing = -ray.dot(normal) / distance;
		if (angle >= 1 && !isAllAround() || facing <= 0) {
			return 0;
		}
		double edge = isAllAround() ? 1 : 1 - angle * angle;
		double far = distance / range;
		return edge * edge * (3 - 2 * edge) * Math.sqrt(facing) * (1 - far * far);
	}
}
