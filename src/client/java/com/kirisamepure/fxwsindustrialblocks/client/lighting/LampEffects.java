package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LightPool.Face;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LightPool.Lit;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBeam;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlockEntity;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampColor;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;

/**
 * What block light cannot do: colour. Tints the surfaces in the cone of each lamp and draws the haze in the beam.
 * Surfaces lit by several lamps are drawn once, with the light added up, so that rows of lamps do not burn out.
 */
public final class LampEffects {
	public static final LampEffects INSTANCE = new LampEffects();

	private static final double VIEW_DISTANCE = 160;
	private static final int RETRACE_INTERVAL = 40;
	private static final int TRACES_PER_TICK = 4;
	private static final int SEGMENTS = 24;
	/** Factors for the colour that is already on the screen. */
	private static final float[] YELLOW_TINT = {1.98F, 1.3F, 0.45F};
	private static final float[] WHITE_TINT = {1.6F, 1.75F, 1.95F};
	/** Shader packs already show block light much brighter. */
	private static final float[] YELLOW_TINT_SHADERS = {1.45F, 0.98F, 0.4F};
	private static final float[] WHITE_TINT_SHADERS = {0.98F, 1.08F, 1.24F};
	private static final float[] YELLOW_HAZE = {1.0F, 0.66F, 0.22F};
	private static final float[] WHITE_HAZE = {0.82F, 0.92F, 1.0F};

	private static final float GLOW = 0.2F;
	private static final float GLOW_SHADERS = 0.08F;

	private final Map<LampBlockEntity, Lamp> lamps = new IdentityHashMap<>();
	private Map<Long, List<Patch>> sections = Map.of();
	private boolean changed;
	private long ticks;

	private static final class Lamp {
		private BlockState state;
		private LampBeam beam;
		private Map<Face, Lit> pool = Map.of();
		private long traced = Long.MIN_VALUE / 2;
	}

	/** One face: four corners with the yellow and the white light on each. */
	private record Patch(Vec3[] corners, float[] yellow, float[] white, int sky) {
	}

	private LampEffects() {
	}

	public void add(LampBlockEntity lamp) {
		lamps.put(lamp, new Lamp());
	}

	public void remove(LampBlockEntity lamp) {
		changed |= lamps.remove(lamp) != null;
	}

	/** Number of lit faces, for tests. */
	public int litFaces() {
		return sections.values().stream().mapToInt(List::size).sum();
	}

	public void tick(Minecraft client) {
		ticks++;
		if (client.level == null || client.player == null) {
			return;
		}
		Vec3 camera = client.gameRenderer.getMainCamera().getPosition();
		List<Lamp> due = new ArrayList<>();
		for (Map.Entry<LampBlockEntity, Lamp> entry : lamps.entrySet()) {
			LampBlockEntity blockEntity = entry.getKey();
			Lamp lamp = entry.getValue();
			BlockState state = blockEntity.getBlockState();
			if (blockEntity.getLevel() != client.level || !(state.getBlock() instanceof LampBlock block)) {
				continue;
			}
			if (state != lamp.state) {
				lamp.state = state;
				lamp.beam = block.beam(state, blockEntity.getBlockPos());
				lamp.traced = Long.MIN_VALUE / 2;
				changed = true;
			}
			if (ticks - lamp.traced >= RETRACE_INTERVAL && lamp.beam.origin().closerThan(camera, VIEW_DISTANCE)) {
				due.add(lamp);
			}
		}
		due.sort(Comparator.comparingLong(lamp -> lamp.traced));
		for (Lamp lamp : due.subList(0, Math.min(TRACES_PER_TICK, due.size()))) {
			lamp.traced = ticks;
			Map<Face, Lit> pool = LightPool.trace(client.level, lamp.beam);
			if (!pool.equals(lamp.pool)) {
				lamp.pool = pool;
				changed = true;
			}
		}
		if (changed) {
			changed = false;
			merge();
		}
	}

	private void merge() {
		Map<Face, Patch> patches = new HashMap<>();
		for (Lamp lamp : lamps.values()) {
			if (lamp.state == null) {
				continue;
			}
			boolean yellow = lamp.state.getValue(LampBlock.COLOR) == LampColor.YELLOW;
			lamp.pool.forEach((face, lit) -> {
				Patch patch = patches.computeIfAbsent(face, key -> new Patch(key.corners(), new float[4], new float[4], lit.sky()));
				float[] light = yellow ? patch.yellow : patch.white;
				light[0] += lit.a();
				light[1] += lit.b();
				light[2] += lit.c();
				light[3] += lit.d();
			});
		}
		Map<Long, List<Patch>> result = new HashMap<>();
		patches.forEach((face, patch) -> result.computeIfAbsent(SectionPos.asLong(face.pos()), key -> new ArrayList<>()).add(patch));
		sections = result;
	}

	/** Without a shader pack: in the middle of the world, so that water and fog in front stay in front. */
	public void render(WorldRenderContext context) {
		if (!ShaderPackCompat.active() && context.consumers() instanceof MultiBufferSource.BufferSource buffers) {
			draw(context.matrices().last(), buffers, false);
		}
	}

	/**
	 * A shader pack replaces the shaders of everything in the world and knows nothing of these effects, they would
	 * be lost. So they are drawn onto its finished picture.
	 */
	public void renderAfterShaderPack() {
		if (!lamps.isEmpty() && ShaderPackCompat.active()) {
			Minecraft client = Minecraft.getInstance();
			Matrix4fStack modelView = RenderSystem.getModelViewStack();
			modelView.pushMatrix();
			modelView.rotation(client.gameRenderer.getMainCamera().rotation().conjugate(new Quaternionf()));
			draw(new PoseStack().last(), client.renderBuffers().bufferSource(), true);
			modelView.popMatrix();
		}
	}

	private void draw(PoseStack.Pose pose, MultiBufferSource.BufferSource buffers, boolean shaders) {
		Minecraft client = Minecraft.getInstance();
		if (lamps.isEmpty() || client.level == null) {
			return;
		}
		Vec3 camera = client.gameRenderer.getMainCamera().getPosition();
		Vec3 look = new Vec3(client.gameRenderer.getMainCamera().getLookVector());
		// 0 at night, 1 at noon
		float daylight = Mth.clamp((client.level.getSkyDarken(1.0F) - 0.2F) / 0.8F, 0, 1);

		pools(buffers, LampRenderTypes.POOL, pose, camera, look, daylight, shaders);
		pools(buffers, LampRenderTypes.GLOW, pose, camera, look, daylight, shaders);

		VertexConsumer beams = buffers.getBuffer(LampRenderTypes.BEAM);
		for (Lamp lamp : lamps.values()) {
			if (lamp.state != null && lamp.beam.origin().closerThan(camera, VIEW_DISTANCE)) {
				beam(beams, pose, lamp, camera, darkness(client.level, lamp.beam, daylight));
			}
		}
		buffers.endBatch(LampRenderTypes.BEAM);
	}

	private void pools(MultiBufferSource.BufferSource buffers, RenderType type, PoseStack.Pose pose, Vec3 camera, Vec3 look, float daylight, boolean shaders) {
		VertexConsumer buffer = buffers.getBuffer(type);
		sections.forEach((key, patches) -> {
			Vec3 center = Vec3.atCenterOf(SectionPos.of(key).center()).subtract(camera);
			double distance = center.length();
			// Behind the camera or too far away. 14 is the radius of a section.
			if (distance < VIEW_DISTANCE && center.dot(look) > -14) {
				float fade = (float) Mth.clamp((VIEW_DISTANCE - distance) / 32, 0, 1);
				for (Patch patch : patches) {
					pool(buffer, pose, patch, camera, fade * (1 - daylight * 0.9F * patch.sky / 15), type == LampRenderTypes.GLOW, shaders);
				}
			}
		});
		buffers.endBatch(type);
	}

	private static float darkness(ClientLevel level, LampBeam beam, float daylight) {
		return 1 - daylight * 0.9F * level.getBrightness(LightLayer.SKY, beam.lamp()) / 15;
	}

	private static void pool(VertexConsumer buffer, PoseStack.Pose pose, Patch patch, Vec3 camera, float strength, boolean glow, boolean shaders) {
		for (int i = 0; i < 4; i++) {
			float yellow = patch.yellow[i];
			float white = patch.white[i];
			float total = yellow + white;
			float amount = total == 0 ? 0 : (1 - (float) Math.exp(-2.2F * total)) * strength;
			float share = total == 0 ? 0 : yellow / total;
			Vec3 at = patch.corners[i].subtract(camera);
			if (glow) {
				buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(Mth.lerp(share, WHITE_HAZE[0], YELLOW_HAZE[0]),
						Mth.lerp(share, WHITE_HAZE[1], YELLOW_HAZE[1]), Mth.lerp(share, WHITE_HAZE[2], YELLOW_HAZE[2]), amount * (shaders ? GLOW_SHADERS : GLOW));
				continue;
			}
			buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(
					tint(amount, share, 0, shaders), tint(amount, share, 1, shaders), tint(amount, share, 2, shaders), 1.0F);
		}
	}

	private static float tint(float amount, float yellow, int channel, boolean shaders) {
		float[] whiteTint = shaders ? WHITE_TINT_SHADERS : WHITE_TINT;
		float[] yellowTint = shaders ? YELLOW_TINT_SHADERS : YELLOW_TINT;
		return Mth.lerp(amount, 1, Mth.lerp(yellow, whiteTint[channel], yellowTint[channel])) / 2;
	}

	private static void beam(VertexConsumer buffer, PoseStack.Pose pose, Lamp lamp, Vec3 camera, float strength) {
		LampBeam beam = lamp.beam;
		float[] color = lamp.state.getValue(LampBlock.COLOR) == LampColor.YELLOW ? YELLOW_HAZE : WHITE_HAZE;
		boolean strong = beam.range() > 16;
		double length = strong ? 11 : 2.2;
		double start = strong ? 0.27 : 0.08;
		double spread = Math.tan(beam.halfAngle()) * 0.65;
		Vec3 from = beam.origin().subtract(camera);
		Vec3 view = from.scale(-1);

		// The side of the cone, fading out along the beam and where it is seen edge-on, so that it has no hard outline.
		int rings = 4;
		for (int i = 0; i < SEGMENTS; i++) {
			for (int ring = 0; ring < rings; ring++) {
				double near = length * ring * ring / (rings * rings);
				double far = length * (ring + 1) * (ring + 1) / (rings * rings);
				haze(buffer, pose, beam, from, i, near, start + near * spread, length, spread, color, strength * 0.22F);
				haze(buffer, pose, beam, from, i + 1, near, start + near * spread, length, spread, color, strength * 0.22F);
				haze(buffer, pose, beam, from, i + 1, far, start + far * spread, length, spread, color, strength * 0.22F);
				haze(buffer, pose, beam, from, i, far, start + far * spread, length, spread, color, strength * 0.22F);
			}
		}

		// Glare, stronger when looking into the lamp.
		double into = view.normalize().dot(beam.axis());
		if (into > -0.1 && view.length() > 0.5) {
			double size = (strong ? 1.3 : 0.4) * (0.45 + 0.55 * Math.max(0, into));
			Vec3 toCamera = view.normalize();
			Vec3 center = from.add(toCamera.scale(0.3));
			Vec3 side = Math.abs(toCamera.y) > 0.99 ? new Vec3(1, 0, 0) : toCamera.cross(new Vec3(0, 1, 0)).normalize();
			Vec3 up = side.cross(toCamera);
			float alpha = (float) (0.25 + 0.65 * Math.max(0, into)) * (0.35F + 0.65F * strength);
			for (int i = 0; i < SEGMENTS; i += 2) {
				vertex(buffer, pose, center, color, alpha);
				vertex(buffer, pose, around(center, side, up, i, size * 0.35), color, alpha * 0.3F);
				vertex(buffer, pose, around(center, side, up, i + 1, size * 0.35), color, alpha * 0.3F);
				vertex(buffer, pose, around(center, side, up, i + 2, size * 0.35), color, alpha * 0.3F);
			}
			for (int i = 0; i < SEGMENTS; i++) {
				vertex(buffer, pose, around(center, side, up, i, size * 0.35), color, alpha * 0.3F);
				vertex(buffer, pose, around(center, side, up, i + 1, size * 0.35), color, alpha * 0.3F);
				vertex(buffer, pose, around(center, side, up, i + 1, size), color, 0);
				vertex(buffer, pose, around(center, side, up, i, size), color, 0);
			}
		}
	}

	private static void haze(VertexConsumer buffer, PoseStack.Pose pose, LampBeam beam, Vec3 from, int segment, double along, double radius,
			double length, double spread, float[] color, float alpha) {
		Vec3 point = around(from.add(beam.axis().scale(along)), beam.right(), beam.up(), segment, radius);
		Vec3 normal = around(beam.axis().scale(-spread), beam.right(), beam.up(), segment, 1).normalize();
		double edge = Math.abs(normal.dot(point.normalize()));
		double fade = 1 - along / length;
		vertex(buffer, pose, point, color, (float) (alpha * fade * fade * edge * edge));
	}

	private static Vec3 around(Vec3 center, Vec3 right, Vec3 up, int segment, double radius) {
		double angle = Math.PI * 2 * segment / SEGMENTS;
		return center.add(right.scale(Math.cos(angle) * radius)).add(up.scale(Math.sin(angle) * radius));
	}

	private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Vec3 at, float[] color, float alpha) {
		buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(color[0], color[1], color[2], alpha);
	}
}
