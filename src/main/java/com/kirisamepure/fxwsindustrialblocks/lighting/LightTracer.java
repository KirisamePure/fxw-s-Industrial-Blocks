package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** Follows a ray of light to the first surface that stops it. Used by both sides, so light and looks agree. */
public final class LightTracer {
	public static final AABB CUBE = new AABB(0, 0, 0, 1, 1, 1);

	private LightTracer() {
	}

	/** @param box the part of the block that was hit, relative to the block */
	public record Hit(BlockPos pos, Direction side, AABB box, double distance) {
		/** Whether the block is a plain cube, as far as collisions are concerned. */
		public boolean fullBlock() {
			return box == CUBE;
		}
	}

	/** @return null if nothing is hit within range, or if the ray starts inside a block */
	@Nullable
	public static Hit trace(Level level, Vec3 from, Vec3 direction, double range) {
		return trace(level, from, direction, range, false);
	}

	/** @param unloaded whether light passes through chunks that are not loaded, as if they were empty */
	@Nullable
	public static Hit trace(Level level, Vec3 from, Vec3 direction, double range, boolean unloaded) {
		BlockPos.MutableBlockPos pos = BlockPos.containing(from).mutable();
		int stepX = direction.x > 0 ? 1 : -1;
		int stepY = direction.y > 0 ? 1 : -1;
		int stepZ = direction.z > 0 ? 1 : -1;
		double deltaX = Math.abs(1 / direction.x);
		double deltaY = Math.abs(1 / direction.y);
		double deltaZ = Math.abs(1 / direction.z);
		double nextX = first(from.x, pos.getX(), direction.x, deltaX);
		double nextY = first(from.y, pos.getY(), direction.y, deltaY);
		double nextZ = first(from.z, pos.getZ(), direction.z, deltaZ);
		double distance = 0;
		Direction side = null;
		Vec3 to = null;
		LevelChunkSection section = null;
		long sectionKey = Long.MIN_VALUE;

		while (distance <= range) {
			// Long rays mostly cross empty sections, which are only looked at once.
			long key = SectionPos.asLong(pos);
			if (key != sectionKey) {
				boolean loaded = level.isLoaded(pos);
				if (!loaded && !unloaded) {
					return null;
				}
				sectionKey = key;
				section = loaded ? level.getChunkAt(pos).getSection(level.getSectionIndex(pos.getY())) : null;
				if (section != null && section.hasOnlyAir()) {
					section = null;
				}
			}
			if (section == null) {
				// Nothing in here: go straight to where the ray leaves the section.
				int minX = pos.getX() & ~15;
				int minY = pos.getY() & ~15;
				int minZ = pos.getZ() & ~15;
				double outX = first(from.x, stepX > 0 ? minX + 15 : minX, direction.x, deltaX);
				double outY = first(from.y, stepY > 0 ? minY + 15 : minY, direction.y, deltaY);
				double outZ = first(from.z, stepZ > 0 ? minZ + 15 : minZ, direction.z, deltaZ);
				distance = Math.min(outX, Math.min(outY, outZ));
				int x = Math.clamp((int) Math.floor(from.x + direction.x * distance), minX, minX + 15);
				int y = Math.clamp((int) Math.floor(from.y + direction.y * distance), minY, minY + 15);
				int z = Math.clamp((int) Math.floor(from.z + direction.z * distance), minZ, minZ + 15);
				if (distance == outX) {
					x = stepX > 0 ? minX + 16 : minX - 1;
					side = stepX > 0 ? Direction.WEST : Direction.EAST;
				} else if (distance == outY) {
					y = stepY > 0 ? minY + 16 : minY - 1;
					side = stepY > 0 ? Direction.DOWN : Direction.UP;
				} else {
					z = stepZ > 0 ? minZ + 16 : minZ - 1;
					side = stepZ > 0 ? Direction.NORTH : Direction.SOUTH;
				}
				pos.set(x, y, z);
				nextX = first(from.x, x, direction.x, deltaX);
				nextY = first(from.y, y, direction.y, deltaY);
				nextZ = first(from.z, z, direction.z, deltaZ);
				continue;
			}
			BlockState state = section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
			if (!state.isAir() && !(state.getBlock() instanceof LampBlock) && !ClearBlocks.isClear(state)) {
				boolean snow = state.getBlock() instanceof SnowLayerBlock;
				if (state.isCollisionShapeFullBlock(level, pos) && !snow) {
					// Other blocks that can be seen through, but not tinted glass
					if (state.canOcclude() || state.getLightBlock() >= ClearBlocks.OPAQUE || state.getBlock() instanceof LeavesBlock) {
						return side == null ? null : new Hit(pos.immutable(), side, CUBE, distance);
					}
				} else if (snow || !state.getCollisionShape(level, pos).isEmpty()) {
					if (to == null) {
						to = from.add(direction.scale(range));
					}
					Hit hit = clip(state.getShape(level, pos), from, to, pos);
					if (hit != null) {
						return hit;
					}
				}
			}
			if (nextX < nextY && nextX < nextZ) {
				distance = nextX;
				nextX += deltaX;
				pos.move(stepX, 0, 0);
				side = stepX > 0 ? Direction.WEST : Direction.EAST;
			} else if (nextY < nextZ) {
				distance = nextY;
				nextY += deltaY;
				pos.move(0, stepY, 0);
				side = stepY > 0 ? Direction.DOWN : Direction.UP;
			} else {
				distance = nextZ;
				nextZ += deltaZ;
				pos.move(0, 0, stepZ);
				side = stepZ > 0 ? Direction.NORTH : Direction.SOUTH;
			}
		}
		return null;
	}

	private static double first(double from, int block, double direction, double delta) {
		return direction == 0 ? Double.POSITIVE_INFINITY : (direction > 0 ? block + 1 - from : from - block) * delta;
	}

	@Nullable
	private static Hit clip(VoxelShape shape, Vec3 from, Vec3 to, BlockPos pos) {
		BlockHitResult result = shape.clip(from, to, pos);
		if (result == null || result.isInside()) {
			return null;
		}
		Direction side = result.getDirection();
		Vec3 at = result.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
		double plane = at.get(side.getAxis());
		for (AABB box : shape.toAabbs()) {
			double face = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? box.max(side.getAxis()) : box.min(side.getAxis());
			if (Math.abs(face - plane) < 1.0E-4 && box.inflate(1.0E-4).contains(at)) {
				return new Hit(pos.immutable(), side, box, result.getLocation().distanceTo(from));
			}
		}
		return null;
	}
}
