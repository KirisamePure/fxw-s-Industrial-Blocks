package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlockEntity;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampColor;
import com.kirisamepure.fxwsindustrialblocks.lighting.LighthouseBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.SodiumLampBlock;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.state.BlockState;

/** What block models cannot do: the head of the sodium lamp, tilted and round, and the turning body of the lighthouse lamp. */
public final class LampRenderer implements BlockEntityRenderer<LampBlockEntity, BlockEntityRenderState> {
	/** Left half: metal. Right half: from top to bottom reflector, yellow lens, white lens. */
	private static final RenderType TEXTURE = RenderType.entityCutoutNoCull(IndustrialBlocks.id("textures/entity/sodium_lamp.png"));
	/** Quarters: metal side, lit lens, dark lens. */
	private static final RenderType LIGHTHOUSE = RenderType.entityCutoutNoCull(IndustrialBlocks.id("textures/entity/lighthouse_lamp.png"));
	private static final int SIDES = 12;
	private static final float PX = 1 / 16.0F;

	public LampRenderer(BlockEntityRendererProvider.Context context) {
	}

	@Override
	public BlockEntityRenderState createRenderState() {
		return new BlockEntityRenderState();
	}

	@Override
	public int getViewDistance() {
		return 384;
	}

	@Override
	public void submit(BlockEntityRenderState lamp, PoseStack poses, SubmitNodeCollector collector, CameraRenderState camera) {
		BlockState state = lamp.blockState;
		if (state.getBlock() instanceof LighthouseBlock) {
			poses.pushPose();
			poses.translate(0.5F, 0, 0.5F);
			poses.mulPose(Axis.YP.rotationDegrees((float) -LighthouseEffects.INSTANCE.yaw(state)));
			poses.scale(PX, PX, PX);
			int light = lamp.lightCoords;
			collector.submitCustomGeometry(poses, LIGHTHOUSE, (pose, buffer) -> new Mesh(pose, buffer, light).frustum(state.getValue(LighthouseBlock.ON)));
			poses.popPose();
			return;
		}
		if (!(state.getBlock() instanceof SodiumLampBlock)) {
			return;
		}
		poses.pushPose();
		poses.translate(0.5F, 0.5F, 0.5F);
		// From here on the lamp shines towards positive z.
		poses.mulPose(Axis.YP.rotationDegrees(-state.getValue(LampBlock.FACING).toYRot()));
		poses.translate(0, 0, (float) SodiumLampBlock.JOINT);
		poses.mulPose(Axis.XP.rotationDegrees(state.getValue(SodiumLampBlock.ANGLE).degrees()));
		poses.scale(PX, PX, PX);
		boolean yellow = state.getValue(LampBlock.COLOR) == LampColor.YELLOW;
		int light = lamp.lightCoords;
		collector.submitCustomGeometry(poses, TEXTURE, (pose, buffer) -> head(new Mesh(pose, buffer, light), yellow));
		poses.popPose();
	}

	/** Lengths in pixels, with the joint at 0. */
	private static void head(Mesh mesh, boolean yellow) {
		// Ballast housing with cooling fins
		mesh.box(-2.5F, -2.5F, -3, 2.5F, 2.5F, 1);
		for (float z = -2.5F; z < 1; z += 1.25F) {
			mesh.box(-3, -3, z, 3, 3, z + 0.5F);
		}
		// Cone, rim and the reflector inside
		mesh.cone(2.2F, 1, 5.6F, 7, 0, 0, 0.5F, 0.5F, true);
		mesh.cone(6.1F, 7, 6.1F, 8, 0, 0.5F, 0.5F, 0.75F, true);
		mesh.cone(5.6F, 7, 6.1F, 7, 0, 0.5F, 0.5F, 0.75F, true);
		mesh.cone(5.6F, 8, 6.1F, 8, 0, 0.5F, 0.5F, 0.75F, false);
		mesh.cone(3.6F, 4.5F, 5.6F, 8, 0.5F, 0, 1, 0.25F, false);
		// Lens
		mesh.light = LightTexture.FULL_BRIGHT;
		mesh.disc(4.6F, 6, yellow ? 0.25F : 0.625F, 0.375F);
	}

	private static final class Mesh {
		private final PoseStack.Pose pose;
		private final VertexConsumer buffer;
		private int light;

		private Mesh(PoseStack.Pose pose, VertexConsumer buffer, int light) {
			this.pose = pose;
			this.buffer = buffer;
			this.light = light;
		}

		private void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz) {
			buffer.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
		}

		private static float sin(int side) {
			return (float) Math.sin(Math.PI * 2 * side / SIDES);
		}

		private static float cos(int side) {
			return (float) Math.cos(Math.PI * 2 * side / SIDES);
		}

		/** Side of a cone between two circles, seen from outside or from inside. */
		private void cone(float r0, float z0, float r1, float z1, float u0, float v0, float u1, float v1, boolean outside) {
			float length = (float) Math.hypot(r1 - r0, z1 - z0);
			float out = (z1 - z0) / length * (outside ? 1 : -1);
			float along = -(r1 - r0) / length * (outside ? 1 : -1);
			for (int i = 0; i < SIDES; i++) {
				float left = u0 + (u1 - u0) * i / SIDES;
				float right = u0 + (u1 - u0) * (i + 1) / SIDES;
				vertex(cos(i) * r0, sin(i) * r0, z0, left, v0, cos(i) * out, sin(i) * out, along);
				vertex(cos(i + 1) * r0, sin(i + 1) * r0, z0, right, v0, cos(i + 1) * out, sin(i + 1) * out, along);
				vertex(cos(i + 1) * r1, sin(i + 1) * r1, z1, right, v1, cos(i + 1) * out, sin(i + 1) * out, along);
				vertex(cos(i) * r1, sin(i) * r1, z1, left, v1, cos(i) * out, sin(i) * out, along);
			}
		}

		/** The slender body of the lighthouse lamp: a square that tapers upwards, with a lens at the front and the back. */
		private void frustum(boolean on) {
			float y0 = 2.5F;
			float y1 = 15;
			float r0 = 4;
			float r1 = 2.25F;
			int metal = light;
			for (int side = 0; side < 4; side++) {
				boolean lens = side % 2 == 0;
				light = lens && on ? LightTexture.FULL_BRIGHT : metal;
				float u = lens && on ? 0.5F : 0;
				float v = lens && !on ? 0.5F : 0;
				float nx = side == 1 ? 1 : side == 3 ? -1 : 0;
				float nz = side == 0 ? 1 : side == 2 ? -1 : 0;
				// Fully lit lenses are not shaded by their direction
				float ny = lens && on ? 1 : 0.14F;
				float sx = nz;
				float sz = -nx;
				vertex(nx * r0 - sx * r0, y0, nz * r0 - sz * r0, u, v + 0.5F, lens && on ? 0 : nx, ny, lens && on ? 0 : nz);
				vertex(nx * r0 + sx * r0, y0, nz * r0 + sz * r0, u + 0.5F, v + 0.5F, lens && on ? 0 : nx, ny, lens && on ? 0 : nz);
				vertex(nx * r1 + sx * r1, y1, nz * r1 + sz * r1, u + 0.5F, v, lens && on ? 0 : nx, ny, lens && on ? 0 : nz);
				vertex(nx * r1 - sx * r1, y1, nz * r1 - sz * r1, u, v, lens && on ? 0 : nx, ny, lens && on ? 0 : nz);
			}
		}

		private void disc(float radius, float z, float v, float size) {
			for (int i = 0; i < SIDES; i += 2) {
				discVertex(0, 0, z, v, size);
				for (int side = i; side <= i + 2; side++) {
					discVertex(cos(side) * radius, sin(side) * radius, z, v, size, radius);
				}
			}
		}

		private void discVertex(float x, float y, float z, float v, float size) {
			discVertex(x, y, z, v, size, 1);
		}

		private void discVertex(float x, float y, float z, float v, float size, float radius) {
			vertex(x, y, z, 0.75F + x / radius * 0.24F, v + size * (0.5F + y / radius * 0.48F), 0, 0, 1);
		}

		private void box(float x0, float y0, float z0, float x1, float y1, float z1) {
			face(x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, 0, 0, -1);
			face(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1);
			face(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0);
			face(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0);
			face(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0);
			face(x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, 1, 0, 0);
		}

		private void face(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, float nx, float ny, float nz) {
			vertex(ax, ay, az, 0, 0.75F, nx, ny, nz);
			vertex(bx, by, bz, 0, 1, nx, ny, nz);
			vertex(cx, cy, cz, 0.5F, 1, nx, ny, nz);
			vertex(dx, dy, dz, 0.5F, 0.75F, nx, ny, nz);
		}
	}
}
