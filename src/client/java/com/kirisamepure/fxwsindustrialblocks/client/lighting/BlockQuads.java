package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import com.kirisamepure.fxwsindustrialblocks.lighting.ClearBlocks;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightTracer.Hit;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableMesh;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

/**
 * What a block looks like at its place in the world. The shape for collisions is only made of boxes, light drawn on
 * those floats in front of slopes and other blocks that are not.
 */
final class BlockQuads {
	private static final double SMALL = 1.0E-4;

	/**
	 * @param side the direction this quad faces most
	 * @param solid whether its texture has no holes
	 */
	record Quad(Vec3[] corners, float[] u, float[] v, float red, float green, float blue, Vec3 normal, Direction side, boolean solid) {
	}

	/** A corner of a part of a quad, seen from the front: its place there, and how much of three corners of the quad is in it. */
	private record Point(double x, double y, double a, double b, double c) {
		private Point to(Point other, double part) {
			return new Point(x + (other.x - x) * part, y + (other.y - y) * part, a + (other.a - a) * part, b + (other.b - b) * part, c + (other.c - c) * part);
		}
	}

	private BlockQuads() {
	}

	/** Whether the hit is on a block that may look different from its boxes. */
	static boolean needed(ClientLevel level, Hit hit) {
		if (!hit.fullBlock()) {
			return true;
		}
		BlockState state = level.getBlockState(hit.pos());
		return !state.canOcclude() && !(state.getBlock() instanceof LeavesBlock);
	}

	/**
	 * All quads of a block, in world coordinates. Empty if it is not drawn as a part of the chunk.
	 *
	 * @param tinted whether the colour of the biome is wanted
	 */
	static List<Quad> of(ClientLevel level, BlockPos pos, boolean tinted) {
		BlockState state = level.getBlockState(pos);
		return of(level, pos, tinted, side -> side != null && !Block.shouldRenderFace(state, level.getBlockState(pos.relative(side)), side));
	}

	private static List<Quad> of(ClientLevel level, BlockPos pos, boolean tinted, Predicate<Direction> hidden) {
		Minecraft client = Minecraft.getInstance();
		BlockState state = level.getBlockState(pos);
		Vec3 corner = Vec3.atLowerCornerOf(pos).add(state.getOffset(pos));
		MutableMesh mesh = Renderer.get().mutableMesh();
		client.getBlockRenderer().getBlockModel(state).emitQuads(mesh.emitter(), new View(level), pos, state, RandomSource.create(state.getSeed(pos)), hidden);
		ChunkSectionLayer layer = ItemBlockRenderTypes.getChunkRenderType(state);
		List<Quad> quads = new ArrayList<>();
		mesh.forEach(quad -> {
			Vec3[] corners = new Vec3[4];
			float[] u = new float[4];
			float[] v = new float[4];
			for (int i = 0; i < 4; i++) {
				corners[i] = corner.add(quad.x(i), quad.y(i), quad.z(i));
				u[i] = quad.u(i);
				v[i] = quad.v(i);
			}
			Vec3 normal = corners[2].subtract(corners[0]).cross(corners[3].subtract(corners[1]));
			if (normal.lengthSqr() < 1.0E-10) {
				return;
			}
			int color = quad.color(0);
			int tint = !tinted || quad.tintIndex() < 0 ? -1 : client.getBlockColors().getColor(state, new View(level), pos, quad.tintIndex());
			quads.add(new Quad(corners, u, v, part(color, tint, 16), part(color, tint, 8), part(color, tint, 0), normal.normalize(), quad.lightFace(),
					(quad.renderLayer() == null ? layer : quad.renderLayer()) == ChunkSectionLayer.SOLID));
		});
		return quads;
	}

	private static float part(int color, int tint, int shift) {
		return (color >> shift & 255) / 255.0F * (tint >> shift & 255) / 255.0F;
	}

	/**
	 * The parts of all quads that are not covered by the block next to them. Many models keep sides that nobody can see.
	 * Light is drawn a little in front of its surface, so along the edges of a block it would show on those as bright lines.
	 *
	 * @param known quads of blocks that were already looked up
	 */
	static List<Quad> uncovered(ClientLevel level, BlockPos pos, Map<BlockPos, List<Quad>> known) {
		List<Quad> found = new ArrayList<>();
		for (Quad quad : of(level, pos, true)) {
			if (!isOnSide(quad, pos)) {
				found.add(quad);
				continue;
			}
			BlockPos next = pos.relative(quad.side);
			BlockState state = level.getBlockState(next);
			if (state.isSolidRender()) {
				continue;
			}
			if (state.getRenderShape() != RenderShape.MODEL || ClearBlocks.isClear(state)) {
				found.add(quad);
				continue;
			}
			List<Quad> covers = new ArrayList<>();
			for (Quad other : known.computeIfAbsent(next, key -> of(level, key, false, side -> false))) {
				if (other.solid && other.side == quad.side.getOpposite() && isOnSide(other, next)) {
					covers.add(other);
				}
			}
			cut(quad, covers, found);
		}
		return found;
	}

	/** Whether the quad lies in the side of its block, where the next block begins. */
	private static boolean isOnSide(Quad quad, BlockPos pos) {
		Direction.Axis axis = quad.side.getAxis();
		double side = pos.get(axis) + (quad.side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0);
		for (Vec3 corner : quad.corners) {
			if (Math.abs(corner.get(axis) - side) > SMALL) {
				return false;
			}
		}
		return true;
	}

	/** Adds what is left of a quad without the parts behind others in the same plane. */
	private static void cut(Quad quad, List<Quad> covers, List<Quad> out) {
		List<List<Point>> left = new ArrayList<>();
		List<Quad> halves = new ArrayList<>();
		boolean changed = false;
		for (int half = 1; half < 3; half++) {
			int[] corners = {0, half, half + 1};
			List<Point> triangle = new ArrayList<>();
			for (int i = 0; i < 3; i++) {
				triangle.add(point(quad.corners[corners[i]], quad.side, i));
			}
			if (Math.abs(area(triangle)) < SMALL * SMALL) {
				continue;
			}
			List<List<Point>> parts = new ArrayList<>(List.of(triangle));
			for (Quad cover : covers) {
				changed |= remove(parts, cover);
			}
			Quad source = part(quad, corners, List.of(new Point(0, 0, 1, 0, 0), new Point(0, 0, 0, 1, 0), new Point(0, 0, 0, 0, 1)), 0);
			for (List<Point> part : parts) {
				left.add(part);
				halves.add(source);
			}
		}
		if (!changed) {
			out.add(quad);
			return;
		}
		int[] whole = {0, 1, 2};
		for (int i = 0; i < left.size(); i++) {
			for (int first = 0; first + 2 < left.get(i).size(); first += 2) {
				out.add(part(halves.get(i), whole, left.get(i), first));
			}
		}
	}

	private static Point point(Vec3 at, Direction side, int corner) {
		int axis = side.getAxis().ordinal();
		return new Point(at.get(Direction.Axis.VALUES[(axis + 1) % 3]), at.get(Direction.Axis.VALUES[(axis + 2) % 3]), corner == 0 ? 1 : 0, corner == 1 ? 1 : 0, corner == 2 ? 1 : 0);
	}

	/** The first corner of a part and up to three more of it, as a quad. */
	private static Quad part(Quad quad, int[] of, List<Point> points, int first) {
		Vec3[] corners = new Vec3[4];
		float[] u = new float[4];
		float[] v = new float[4];
		for (int i = 0; i < 4; i++) {
			Point point = points.get(i == 0 ? 0 : Math.min(first + i, points.size() - 1));
			corners[i] = quad.corners[of[0]].scale(point.a).add(quad.corners[of[1]].scale(point.b)).add(quad.corners[of[2]].scale(point.c));
			u[i] = (float) (quad.u[of[0]] * point.a + quad.u[of[1]] * point.b + quad.u[of[2]] * point.c);
			v[i] = (float) (quad.v[of[0]] * point.a + quad.v[of[1]] * point.b + quad.v[of[2]] * point.c);
		}
		return new Quad(corners, u, v, quad.red, quad.green, quad.blue, quad.normal, quad.side, quad.solid);
	}

	/** Takes what a quad covers out of all parts. False if that is nothing. */
	private static boolean remove(List<List<Point>> parts, Quad cover) {
		List<Point> outline = new ArrayList<>();
		for (Vec3 corner : cover.corners) {
			outline.add(point(corner, cover.side, 0));
		}
		double turn = Math.signum(area(outline));
		List<List<Point>> left = new ArrayList<>();
		boolean changed = false;
		for (List<Point> part : parts) {
			List<Point> inside = part;
			List<List<Point>> outside = new ArrayList<>();
			for (int i = 0; i < 4 && !inside.isEmpty(); i++) {
				Point from = outline.get(i);
				Point to = outline.get((i + 1) % 4);
				if (Math.hypot(to.x - from.x, to.y - from.y) < SMALL) {
					continue;
				}
				List<Point> beyond = side(inside, from, to, -turn);
				if (Math.abs(area(beyond)) > SMALL) {
					outside.add(beyond);
				}
				inside = side(inside, from, to, turn);
			}
			if (Math.abs(area(inside)) > SMALL) {
				changed = true;
				left.addAll(outside);
			} else {
				left.add(part);
			}
		}
		parts.clear();
		parts.addAll(left);
		return changed;
	}

	/** The part of a convex shape on one side of a line. */
	private static List<Point> side(List<Point> shape, Point from, Point to, double sign) {
		List<Point> found = new ArrayList<>();
		for (int i = 0; i < shape.size(); i++) {
			Point point = shape.get(i);
			Point next = shape.get((i + 1) % shape.size());
			double here = sign * ((to.x - from.x) * (point.y - from.y) - (to.y - from.y) * (point.x - from.x));
			double there = sign * ((to.x - from.x) * (next.y - from.y) - (to.y - from.y) * (next.x - from.x));
			if (here >= 0) {
				found.add(point);
			}
			if (here > 0 && there < 0 || here < 0 && there > 0) {
				found.add(point.to(next, here / (here - there)));
			}
		}
		return found;
	}

	private static double area(List<Point> shape) {
		double sum = 0;
		for (int i = 0; i < shape.size(); i++) {
			Point point = shape.get(i);
			Point next = shape.get((i + 1) % shape.size());
			sum += point.x * next.y - point.y * next.x;
		}
		return sum / 2;
	}

	/** The quads that face a lamp. */
	static List<Quad> facing(ClientLevel level, BlockPos pos, Vec3 lamp) {
		List<Quad> quads = uncovered(level, pos, new HashMap<>());
		quads.removeIf(quad -> quad.corners[0].subtract(lamp).dot(quad.normal) >= 0);
		return quads;
	}

	/** The world as models may see it from any thread: looking up a block entity must not create it. */
	private record View(ClientLevel level) implements BlockAndTintGetter {
		@Override
		public float getShade(Direction direction, boolean shade) {
			return level.getShade(direction, shade);
		}

		@Override
		public LevelLightEngine getLightEngine() {
			return level.getLightEngine();
		}

		@Override
		public int getBlockTint(BlockPos pos, ColorResolver resolver) {
			return level.getBlockTint(pos, resolver);
		}

		@Override
		public BlockEntity getBlockEntity(BlockPos pos) {
			return level.getChunkAt(pos).getBlockEntities().get(pos);
		}

		@Override
		public BlockState getBlockState(BlockPos pos) {
			return level.getBlockState(pos);
		}

		@Override
		public FluidState getFluidState(BlockPos pos) {
			return level.getFluidState(pos);
		}

		@Override
		public int getHeight() {
			return level.getHeight();
		}

		@Override
		public int getMinY() {
			return level.getMinY();
		}
	}
}
