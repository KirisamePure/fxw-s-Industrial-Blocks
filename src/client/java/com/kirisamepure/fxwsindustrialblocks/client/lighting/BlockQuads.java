package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.util.ArrayList;
import java.util.List;

import com.kirisamepure.fxwsindustrialblocks.lighting.LightTracer;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightTracer.Hit;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableMesh;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * What a block looks like at its place in the world. The shape for collisions is only made of boxes, light drawn on
 * those floats in front of slopes and other blocks that are not.
 */
final class BlockQuads {
	/** @param side the direction this quad faces most */
	record Quad(Vec3[] corners, float[] u, float[] v, float red, float green, float blue, Vec3 normal, Direction side) {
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

	/** All quads of a block, in world coordinates. Empty if it is not drawn as a part of the chunk. */
	static List<Quad> of(ClientLevel level, BlockPos pos) {
		Minecraft client = Minecraft.getInstance();
		BlockState state = level.getBlockState(pos);
		Vec3 corner = Vec3.atLowerCornerOf(pos).add(state.getOffset(pos));
		MutableMesh mesh = Renderer.get().mutableMesh();
		client.getBlockRenderer().getBlockModel(state).emitQuads(mesh.emitter(), level, pos, state, RandomSource.create(state.getSeed(pos)),
				side -> side != null && !Block.shouldRenderFace(state, level.getBlockState(pos.relative(side)), side));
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
			int tint = quad.tintIndex() < 0 ? -1 : client.getBlockColors().getColor(state, level, pos, quad.tintIndex());
			quads.add(new Quad(corners, u, v, part(color, tint, 16), part(color, tint, 8), part(color, tint, 0), normal.normalize(), quad.lightFace()));
		});
		return quads;
	}

	private static float part(int color, int tint, int shift) {
		return (color >> shift & 255) / 255.0F * (tint >> shift & 255) / 255.0F;
	}

	/** The quads that face a lamp and that its light reaches. */
	static List<Quad> lit(ClientLevel level, BlockPos pos, Vec3 lamp, boolean unloaded) {
		List<Quad> quads = of(level, pos);
		quads.removeIf(quad -> {
			// Triangles have the same corner twice, so this is not always the middle, but always inside.
			Vec3 center = quad.corners[0].add(quad.corners[1]).add(quad.corners[2]).add(quad.corners[3]).scale(0.25);
			Vec3 ray = center.subtract(lamp);
			double distance = ray.length();
			if (ray.dot(quad.normal) >= 0) {
				return true;
			}
			Hit hit = LightTracer.trace(level, lamp, ray.scale(1 / distance), distance, unloaded);
			return hit != null && !hit.pos().equals(pos) && hit.distance() < distance - 0.05;
		});
		return quads;
	}
}
