package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlockEntity;
import com.kirisamepure.fxwsindustrialblocks.lighting.LighthouseBlock;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The turning body of the lighthouse lamp. Other lamps do not move, they are drawn as a part of the chunk. */
public final class LampRenderer implements BlockEntityRenderer<LampBlockEntity, BlockEntityRenderState> {
	/** Quarters: metal side, lit lens, dark lens. */
	private static final RenderType LIGHTHOUSE = RenderType.entityCutoutNoCull(IndustrialBlocks.id("textures/entity/lighthouse_lamp.png"));
	private static final float PX = 1 / 16.0F;

	public LampRenderer(BlockEntityRendererProvider.Context context) {
	}

	@Override
	public BlockEntityRenderState createRenderState() {
		return new BlockEntityRenderState();
	}

	@Override
	public boolean shouldRender(LampBlockEntity lamp, Vec3 camera) {
		return lamp.getBlockState().getBlock() instanceof LighthouseBlock && BlockEntityRenderer.super.shouldRender(lamp, camera);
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
		}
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
	}
}
