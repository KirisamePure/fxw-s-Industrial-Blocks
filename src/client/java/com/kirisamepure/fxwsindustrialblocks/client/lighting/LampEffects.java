package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntToDoubleFunction;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LightPool.Surface;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LightPool.Lit;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBeam;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlockEntity;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampStyle;
import com.kirisamepure.fxwsindustrialblocks.lighting.LighthouseBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightTracer;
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
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

/**
 * What block light cannot do: colour. Tints the surfaces in the cone of each lamp and draws the haze in the beam.
 * Surfaces lit by several lamps are drawn once, with the light added up, so that rows of lamps do not burn out.
 */
public final class LampEffects {
	public static final LampEffects INSTANCE = new LampEffects();

	private static final double VIEW_DISTANCE = 256;
	private static final int RETRACE_INTERVAL = 40;
	/** Large pools of light take longer to trace, so fewer of them are done at once and less often. */
	private static final int FACES_PER_TICK = 4000;
	/** How far the haze of a strong lamp reaches, if nothing is in the way. */
	private static final double HAZE_REACH = 56;
	private static final double HAZE_SPREAD = 0.65;
	static final int SEGMENTS = 24;
	private static final float GLOW = 0.2F;
	private static final float GLOW_SHADERS = 0.08F;

	private final Map<LampBlockEntity, Lamp> lamps = new IdentityHashMap<>();
	private Map<Long, List<Patch>> sections = Map.of();
	private boolean changed;
	private long ticks;
	/** How the world was drawn in this frame. */
	private final Matrix4f worldView = new Matrix4f();

	private static final class Lamp {
		private BlockState state;
		private LampBeam beam;
		private Map<Surface, Lit> pool = Map.of();
		private double[] haze = new double[SEGMENTS];
		private long traced = Long.MIN_VALUE / 2;
	}

	/** One face, with the light of each style on its four corners. */
	private record Patch(Vec3[] corners, Map<LampStyle, float[]> light, int sky) {
	}

	private LampEffects() {
	}

	public void add(LampBlockEntity lamp) {
		if (lamp.getBlockState().getBlock() instanceof LighthouseBlock) {
			LighthouseEffects.INSTANCE.add(lamp);
		} else {
			lamps.put(lamp, new Lamp());
		}
	}

	public void remove(LampBlockEntity lamp) {
		LighthouseEffects.INSTANCE.remove(lamp);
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
		LighthouseEffects.INSTANCE.tick(client);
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
				LampBeam beam = block.beam(state, blockEntity.getBlockPos());
				if (beam == null) {
					continue;
				}
				lamp.state = state;
				if (!beam.equals(lamp.beam)) {
					lamp.beam = beam;
					lamp.traced = Long.MIN_VALUE / 2;
				}
				changed = true;
			}
			if (ticks - lamp.traced >= RETRACE_INTERVAL + lamp.pool.size() / 50 && lamp.beam.origin().closerThan(camera, VIEW_DISTANCE)) {
				due.add(lamp);
			}
		}
		due.sort(Comparator.comparingLong(lamp -> lamp.traced));
		int faces = 0;
		for (Lamp lamp : due) {
			if (faces >= FACES_PER_TICK) {
				break;
			}
			lamp.traced = ticks;
			lamp.haze = haze(client.level, lamp.beam);
			Map<Surface, Lit> pool = LightPool.trace(client.level, lamp.beam);
			faces += 500 + pool.size();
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

	/** Where the haze ends along each segment of its side: at the ground, or where it has faded out. */
	private static double[] haze(ClientLevel level, LampBeam beam) {
		double[] lengths = new double[SEGMENTS];
		double reach = hazeReach(beam);
		for (int i = 0; i < SEGMENTS; i++) {
			Vec3 side = around(beam.axis(), beam.right(), beam.up(), i, Math.tan(beam.halfAngle()) * HAZE_SPREAD);
			LightTracer.Hit hit = LightTracer.trace(level, beam.origin(), side.normalize(), reach * side.length());
			lengths[i] = hit == null ? reach : hit.distance() / side.length();
		}
		return lengths;
	}

	private static double hazeReach(LampBeam beam) {
		return beam.range() > 16 ? HAZE_REACH : 2.2;
	}

	private void merge() {
		Map<Surface, Patch> patches = new HashMap<>();
		for (Lamp lamp : lamps.values()) {
			if (lamp.state == null) {
				continue;
			}
			LampBlock block = (LampBlock) lamp.state.getBlock();
			LampStyle style = block.style(lamp.state);
			float strength = block.strength(lamp.state);
			if (strength > 0) {
				lamp.pool.forEach((surface, lit) -> {
					float[] light = patches.computeIfAbsent(surface, key -> new Patch(key.corners(), new EnumMap<>(LampStyle.class), lit.sky()))
							.light.computeIfAbsent(style, key -> new float[4]);
					light[0] += lit.a() * strength;
					light[1] += lit.b() * strength;
					light[2] += lit.c() * strength;
					light[3] += lit.d() * strength;
				});
			}
		}
		Map<Long, List<Patch>> result = new HashMap<>();
		patches.forEach((surface, patch) -> result.computeIfAbsent(SectionPos.asLong(surface.pos()), key -> new ArrayList<>()).add(patch));
		sections = result;
	}

	/** Everything solid is drawn now, nothing translucent yet. Without a shader pack this is the time to tint surfaces. */
	public void render(WorldRenderContext context) {
		if (isEmpty()) {
			return;
		}
		OpaqueDepth.capture();
		RenderSystem.getModelViewMatrix().mul(context.matrices().last().pose(), worldView);
		if (!ShaderPackCompat.active() && context.consumers() instanceof MultiBufferSource.BufferSource buffers) {
			surfaces(context.matrices().last(), buffers, false);
		}
	}

	/**
	 * Beams come after glass, clouds and rain, which would otherwise cover them even from behind, and only what is
	 * solid hides them.
	 * A shader pack replaces the shaders of everything in the world and knows nothing of these effects, they would
	 * be lost. So with one the surfaces are tinted on its finished picture, too.
	 */
	public void renderAfterLevel() {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || isEmpty() || !OpaqueDepth.isCaptured()) {
			return;
		}
		Matrix4fStack modelView = RenderSystem.getModelViewStack();
		modelView.pushMatrix();
		// Not just the rotation of the camera: Iris moves the bobbing of the view from the projection to here. Without it
		// the light would shake against the ground while walking.
		modelView.set(worldView);
		PoseStack.Pose pose = new PoseStack().last();
		MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
		OpaqueDepth.use(() -> {
			if (ShaderPackCompat.active()) {
				surfaces(pose, buffers, true);
			}
			beams(client, pose, buffers);
		});
		modelView.popMatrix();
	}

	private boolean isEmpty() {
		return lamps.isEmpty() && LighthouseEffects.INSTANCE.isEmpty();
	}

	/** 0 at night, 1 at noon */
	private static float daylight(Minecraft client) {
		return Mth.clamp((client.level.getSkyDarken(1.0F) - 0.2F) / 0.8F, 0, 1);
	}

	private void surfaces(PoseStack.Pose pose, MultiBufferSource.BufferSource buffers, boolean shaders) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return;
		}
		Vec3 camera = client.gameRenderer.getMainCamera().getPosition();
		Vec3 look = new Vec3(client.gameRenderer.getMainCamera().getLookVector());
		float daylight = daylight(client);

		LighthouseEffects.INSTANCE.drawSurfaces(client, pose, buffers, camera, daylight);
		if (lamps.isEmpty()) {
			return;
		}
		pools(buffers, LampRenderTypes.POOL, pose, camera, look, daylight, shaders);
		pools(buffers, LampRenderTypes.GLOW, pose, camera, look, daylight, shaders);
	}

	private void beams(Minecraft client, PoseStack.Pose pose, MultiBufferSource.BufferSource buffers) {
		Vec3 camera = client.gameRenderer.getMainCamera().getPosition();
		float daylight = daylight(client);
		LighthouseEffects.INSTANCE.drawBeams(client, pose, buffers, camera, daylight);
		VertexConsumer beams = buffers.getBuffer(LampRenderTypes.BEAM);
		for (Lamp lamp : lamps.values()) {
			if (lamp.state != null && ((LampBlock) lamp.state.getBlock()).isFloodlight() && lamp.beam.origin().closerThan(camera, VIEW_DISTANCE)) {
				float fade = (float) Mth.clamp((VIEW_DISTANCE - lamp.beam.origin().distanceTo(camera)) / 32, 0, 1);
				beam(beams, pose, lamp, camera, fade * darkness(client.level, lamp.beam, daylight));
			}
		}
		buffers.endBatch(LampRenderTypes.BEAM);
	}

	private void pools(MultiBufferSource.BufferSource buffers, RenderType type, PoseStack.Pose pose, Vec3 camera, Vec3 look, float daylight, boolean shaders) {
		VertexConsumer buffer = buffers.getBuffer(type);
		// Chunks at the edge and new ones are known but not drawn, there is no surface to tint yet.
		Minecraft client = Minecraft.getInstance();
		double drawn = client.options.getEffectiveRenderDistance() * 16 - 8;
		sections.forEach((key, patches) -> {
			Vec3 center = Vec3.atCenterOf(SectionPos.of(key).center()).subtract(camera);
			double distance = center.length();
			// Behind the camera or too far away. 14 is the radius of a section.
			if (distance < VIEW_DISTANCE && center.horizontalDistance() < drawn + 12 && center.dot(look) > -14 && client.levelRenderer.isSectionCompiled(SectionPos.of(key).center())) {
				for (Patch patch : patches) {
					Vec3 at = patch.corners[0].subtract(camera);
					float fade = (float) Mth.clamp(Math.min((VIEW_DISTANCE - 14 - at.length()) / 32, (drawn - at.horizontalDistance()) / 16), 0, 1);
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
			// The mixture of all colours that fall on this corner
			float total = 0;
			float red = 0;
			float green = 0;
			float blue = 0;
			for (Map.Entry<LampStyle, float[]> entry : patch.light.entrySet()) {
				float light = entry.getValue()[i];
				LampStyle style = entry.getKey();
				float[] color = glow ? style.haze : shaders ? style.shaderTint : style.tint;
				total += light;
				red += light * color[0];
				green += light * color[1];
				blue += light * color[2];
			}
			float amount = (1 - (float) Math.exp(-2.2F * total)) * strength;
			float share = total == 0 ? 0 : 1 / total;
			Vec3 at = patch.corners[i].subtract(camera);
			buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z);
			if (glow) {
				buffer.setColor(red * share, green * share, blue * share, amount * (shaders ? GLOW_SHADERS : GLOW));
			} else {
				buffer.setColor(Mth.lerp(amount, 1, red * share) / 2, Mth.lerp(amount, 1, green * share) / 2, Mth.lerp(amount, 1, blue * share) / 2, 1.0F);
			}
		}
	}

	private static void beam(VertexConsumer buffer, PoseStack.Pose pose, Lamp lamp, Vec3 camera, float strength) {
		LampBeam beam = lamp.beam;
		float[] color = ((LampBlock) lamp.state.getBlock()).style(lamp.state).haze;
		boolean strong = beam.range() > 16;
		Vec3 from = beam.origin().subtract(camera);
		cone(buffer, pose, beam, from, strong ? 0.27 : 0.08, Math.tan(beam.halfAngle()) * HAZE_SPREAD, segment -> lamp.haze[segment], hazeReach(beam),
				strong ? 14 : 4, color, strength * 0.22F, strong ? 5 : 2);

		// Glare, stronger when looking into the lamp.
		Vec3 view = from.scale(-1);
		double into = view.normalize().dot(beam.axis());
		if (into > -0.1 && view.length() > 0.5) {
			glare(buffer, pose, from.add(view.normalize().scale(0.3)), (strong ? 1.3 : 0.4) * (0.45 + 0.55 * Math.max(0, into)), color,
					(float) (0.25 + 0.65 * Math.max(0, into)) * (0.35F + 0.65F * strength));
		}
	}

	/**
	 * The side of a cone of light, fading out along the beam and where it is seen edge-on, so that it has no hard outline.
	 *
	 * @param length where the beam ends, for each segment of its side
	 * @param reach where it would have faded out completely
	 * @param falloff 1 for even fading, more if most of the light is lost early
	 */
	static void cone(VertexConsumer buffer, PoseStack.Pose pose, LampBeam beam, Vec3 from, double start, double spread, IntToDoubleFunction length, double reach,
			int rings, float[] color, float alpha, double falloff) {
		double[] lengths = new double[SEGMENTS + 1];
		for (int i = 0; i <= SEGMENTS; i++) {
			lengths[i] = i == SEGMENTS ? lengths[0] : length.applyAsDouble(i);
		}
		for (int i = 0; i < SEGMENTS; i++) {
			for (int ring = 0; ring < rings; ring++) {
				double near = (double) (ring * ring) / (rings * rings);
				double far = (double) ((ring + 1) * (ring + 1)) / (rings * rings);
				double left = lengths[i];
				double right = lengths[i + 1];
				haze(buffer, pose, beam, from, i, near * left, start + near * left * spread, reach, spread, color, alpha, falloff);
				haze(buffer, pose, beam, from, i + 1, near * right, start + near * right * spread, reach, spread, color, alpha, falloff);
				haze(buffer, pose, beam, from, i + 1, far * right, start + far * right * spread, reach, spread, color, alpha, falloff);
				haze(buffer, pose, beam, from, i, far * left, start + far * left * spread, reach, spread, color, alpha, falloff);
			}
		}
	}

	/** A round glow that always faces the camera, with a soft edge. */
	static void glare(VertexConsumer buffer, PoseStack.Pose pose, Vec3 center, double size, float[] color, float alpha) {
		Vec3 toCamera = center.normalize().scale(-1);
		Vec3 side = Math.abs(toCamera.y) > 0.99 ? new Vec3(1, 0, 0) : toCamera.cross(new Vec3(0, 1, 0)).normalize();
		Vec3 up = side.cross(toCamera);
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

	/** A big round light that always faces the camera, very bright in the middle and fading smoothly to nothing. */
	static void spot(VertexConsumer buffer, PoseStack.Pose pose, Vec3 center, double size, float[] color, float alpha) {
		Vec3 toCamera = center.normalize().scale(-1);
		Vec3 side = Math.abs(toCamera.y) > 0.99 ? new Vec3(1, 0, 0) : toCamera.cross(new Vec3(0, 1, 0)).normalize();
		Vec3 up = side.cross(toCamera);
		int rings = 10;
		for (int ring = 0; ring < rings; ring++) {
			double inner = (double) ring / rings;
			double outer = (double) (ring + 1) / rings;
			float innerAlpha = alpha * (float) Math.pow(1 - inner, 2.5);
			float outerAlpha = alpha * (float) Math.pow(1 - outer, 2.5);
			for (int i = 0; i < SEGMENTS; i++) {
				vertex(buffer, pose, around(center, side, up, i, size * inner), color, innerAlpha);
				vertex(buffer, pose, around(center, side, up, i + 1, size * inner), color, innerAlpha);
				vertex(buffer, pose, around(center, side, up, i + 1, size * outer), color, outerAlpha);
				vertex(buffer, pose, around(center, side, up, i, size * outer), color, outerAlpha);
			}
		}
	}

	private static void haze(VertexConsumer buffer, PoseStack.Pose pose, LampBeam beam, Vec3 from, int segment, double along, double radius,
			double reach, double spread, float[] color, float alpha, double falloff) {
		Vec3 point = around(from.add(beam.axis().scale(along)), beam.right(), beam.up(), segment, radius);
		Vec3 normal = around(beam.axis().scale(-spread), beam.right(), beam.up(), segment, 1).normalize();
		double edge = Math.abs(normal.dot(point.normalize()));
		double fade = 1 - along / reach;
		vertex(buffer, pose, point, color, (float) (alpha * Math.pow(fade, falloff) * edge * edge));
	}

	static Vec3 around(Vec3 center, Vec3 right, Vec3 up, int segment, double radius) {
		double angle = Math.PI * 2 * segment / SEGMENTS;
		return center.add(right.scale(Math.cos(angle) * radius)).add(up.scale(Math.sin(angle) * radius));
	}

	private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Vec3 at, float[] color, float alpha) {
		buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(color[0], color[1], color[2], alpha);
	}
}
