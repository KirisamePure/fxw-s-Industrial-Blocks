package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.util.ArrayList;
import java.util.List;

import com.kirisamepure.fxwsindustrialblocks.lighting.LightTracer.Hit;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableMesh;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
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

	/**
	 * All quads of a block, in world coordinates. Empty if it is not drawn as a part of the chunk.
	 *
	 * @param tinted whether the colour of the biome is wanted, only on the main thread
	 */
	static List<Quad> of(ClientLevel level, BlockPos pos, boolean tinted) {
		Minecraft client = Minecraft.getInstance();
		BlockState state = level.getBlockState(pos);
		Vec3 corner = Vec3.atLowerCornerOf(pos).add(state.getOffset(pos));
		MutableMesh mesh = Renderer.get().mutableMesh();
		client.getBlockRenderer().getBlockModel(state).emitQuads(mesh.emitter(), new View(level), pos, state, RandomSource.create(state.getSeed(pos)),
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
			int tint = !tinted || quad.tintIndex() < 0 ? -1 : client.getBlockColors().getColor(state, level, pos, quad.tintIndex());
			quads.add(new Quad(corners, u, v, part(color, tint, 16), part(color, tint, 8), part(color, tint, 0), normal.normalize(), quad.lightFace()));
		});
		return quads;
	}

	private static float part(int color, int tint, int shift) {
		return (color >> shift & 255) / 255.0F * (tint >> shift & 255) / 255.0F;
	}

	/** The quads that face a lamp. */
	static List<Quad> facing(ClientLevel level, BlockPos pos, Vec3 lamp) {
		List<Quad> quads = of(level, pos, true);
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
