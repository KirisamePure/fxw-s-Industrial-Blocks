package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampMeshes.Moving;
import com.kirisamepure.fxwsindustrialblocks.lighting.FlashlightItem;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampLightBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightTracer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Light of flashlights in the hands of players. Surfaces near a light are drawn once more in their own texture, as bright
 * as the light on them. Further away, where only strong flashlights reach, the finished picture is made brighter.
 * Whoever holds a light at their own eyes sees no shadows, so those are only worked out for lights of others.
 */
public final class Flashlights {
	public static final Flashlights INSTANCE = new Flashlights();

	/** How far surfaces are drawn. From the first number on, the picture is made brighter instead. */
	private static final double NEAR_START = 42;
	private static final double NEAR = 54;
	private static final int MAX_LIGHTS = 8;
	/** Rays in each direction to find shadows. The shader takes this many. */
	private static final int GRID = 32;
	private static final int HOLDER_LIGHT = 6;
	private static final int UNIFORM_SIZE = (8 + GRID * GRID / 4) * 16;
	private static final int SHADOW_INTERVAL = 2;
	/** For blocks that change in front of a light that does not move */
	private static final int STILL_INTERVAL = 10;
	private static final int LENGTHS = 12;
	private static final double HAZE_WIDTH = 0.7;
	private static final double HAZE_RANGE = 48;
	private static final float[] COLOR = {0.84F, 0.93F, 1.0F};

	private final FlashlightMeshes meshes = new FlashlightMeshes();
	private final Map<Integer, Light> lights = new HashMap<>();
	private List<Light> near = List.of();
	private ClientLevel level;
	private long ticks;
	private float daylight;
	private RenderTarget scene;

	/** How far light gets in all directions of the cone, from where the light was at that time. */
	private record Shadows(Vec3 origin, Vec3 right, Vec3 up, Vec3 axis, double width, float[] distances, float[] lengths) {
	}

	/** The light of one player. */
	static final class Light {
		private final Player holder;
		private FlashlightItem item;
		private HumanoidArm arm;
		private Vec3 origin;
		private Vec3 axis;
		/** Held by the camera itself */
		private boolean own;
		private Shadows shadows;
		private CompletableFuture<Shadows> job;
		private long traced = -SHADOW_INTERVAL;
		private MappableRingBuffer uniforms;

		private Light(Player holder) {
			this.holder = holder;
		}

		Vec3 origin() {
			return origin;
		}

		/** How far its light on surfaces is drawn. */
		double near() {
			return Math.min(item.range(), NEAR);
		}

		/** Whether anything of a ball is in the cone. */
		boolean reaches(Vec3 middle, double radius) {
			Vec3 ray = middle.subtract(origin);
			double along = ray.dot(axis);
			double off = Math.sqrt(Math.max(0, ray.lengthSqr() - along * along));
			return along > -radius && off * Math.cos(item.halfAngle()) - along * Math.sin(item.halfAngle()) < radius;
		}

		private void place(Minecraft client, float partial) {
			Camera camera = client.gameRenderer.getMainCamera();
			own = camera.getEntity() == holder && !camera.isDetached();
			if (own) {
				origin = camera.getPosition();
				axis = new Vec3(camera.getLookVector());
				return;
			}
			Vec3 eyes = holder.getEyePosition(partial);
			axis = holder.getViewVector(partial);
			// In front of the hand, unless that is inside a wall
			double yaw = Math.toRadians(holder.getViewYRot(partial));
			double side = arm == HumanoidArm.RIGHT ? -0.34 : 0.34;
			Vec3 lens = eyes.add(Math.cos(yaw) * side, -0.24, Math.sin(yaw) * side).add(axis.scale(1.0));
			Vec3 way = lens.subtract(eyes);
			origin = LightTracer.trace(client.level, eyes, way.normalize(), way.length() + 0.1) == null ? lens : eyes;
		}

		private void trace(ClientLevel level, long ticks) {
			if (job != null && job.isDone()) {
				// If the world changed while it was being read, the next one follows soon.
				shadows = job.isCompletedExceptionally() ? shadows : job.join();
				job = null;
			}
			if (own) {
				shadows = null;
			} else if (job == null && ticks - traced >= (isStill() ? STILL_INTERVAL : SHADOW_INTERVAL)) {
				traced = ticks;
				Vec3 from = origin;
				Vec3 to = axis;
				double range = item.range();
				double spread = Math.tan(item.halfAngle());
				job = CompletableFuture.supplyAsync(() -> shadows(level, from, to, range, spread), LampEffects.WORKER);
			}
		}

		private boolean isStill() {
			return shadows != null && shadows.origin.closerThan(origin, 0.01) && shadows.axis.dot(axis) > 0.99999;
		}

		private void close() {
			if (uniforms != null) {
				uniforms.close();
			}
			if (job != null) {
				job.cancel(false);
			}
		}
	}

	private Flashlights() {
	}

	private static Vec3 right(Vec3 axis) {
		return Math.abs(axis.y) > 0.999 ? new Vec3(1, 0, 0) : axis.cross(new Vec3(0, 1, 0)).normalize();
	}

	private static Shadows shadows(ClientLevel level, Vec3 from, Vec3 axis, double range, double spread) {
		Vec3 right = right(axis);
		Vec3 up = right.cross(axis);
		// A bit more than the cone, which may turn until the next time
		double width = spread * 1.2 + 0.06;
		float[] distances = new float[GRID * GRID];
		for (int i = 0; i < distances.length; i++) {
			double x = ((i % GRID + 0.5) / GRID * 2 - 1) * width;
			double y = ((i / GRID + 0.5) / GRID * 2 - 1) * width;
			distances[i] = (float) distance(level, from, axis.add(right.scale(x)).add(up.scale(y)).normalize(), range, range * 2);
		}
		float[] lengths = new float[LENGTHS];
		double haze = Math.min(range, HAZE_RANGE);
		for (int i = 0; i < LENGTHS; i++) {
			double angle = Math.PI * 2 * i / LENGTHS;
			Vec3 direction = axis.add(right.scale(Math.cos(angle) * spread * HAZE_WIDTH)).add(up.scale(Math.sin(angle) * spread * HAZE_WIDTH)).normalize();
			lengths[i] = (float) (distance(level, from, direction, haze, haze) * direction.dot(axis));
		}
		return new Shadows(from, right, up, axis, width, distances, lengths);
	}

	private static double distance(ClientLevel level, Vec3 from, Vec3 direction, double range, double free) {
		LightTracer.Hit hit = LightTracer.trace(level, from, direction, range);
		return hit == null ? free : hit.distance();
	}

	boolean isEmpty() {
		return near.isEmpty();
	}

	/** Whether there is any light in someone else's hands, whose beam can be seen. */
	boolean hasBeams() {
		return near.stream().anyMatch(light -> !light.own);
	}

	/** Number of lights that are shown, for tests. */
	public int count() {
		return near.size();
	}

	/** Number of surfaces that are ready to be lit, for tests. */
	public int surfaces() {
		return meshes.quads();
	}

	/** How much of one side of a block is lit, for tests. */
	public static double litArea(ClientLevel level, BlockPos pos, Direction side) {
		return BlockQuads.uncovered(level, pos, new HashMap<>()).stream().filter(quad -> quad.side() == side)
				.mapToDouble(quad -> quad.corners()[2].subtract(quad.corners()[0]).cross(quad.corners()[3].subtract(quad.corners()[1])).length() / 2).sum();
	}

	/** Whether surfaces are still being made, for tests. */
	public boolean isBusy() {
		return meshes.isBusy();
	}

	void clear() {
		lights.values().forEach(Light::close);
		lights.clear();
		near = List.of();
		meshes.clear();
	}

	public void blockChanged(BlockPos pos, BlockState before, BlockState after) {
		// Lamps that flicker look the same to a flashlight.
		if (before.getBlock() != after.getBlock() ? !isAirOrLight(before) || !isAirOrLight(after) : !(after.getBlock() instanceof LampBlock)) {
			meshes.blockChanged(pos);
		}
	}

	private static boolean isAirOrLight(BlockState state) {
		return state.isAir() || state.getBlock() instanceof LampLightBlock;
	}

	void chunkLoaded(ChunkPos chunk) {
		meshes.chunkLoaded(chunk);
	}

	void tick(Minecraft client) {
		ticks++;
		level = client.level;
		Vec3 camera = client.gameRenderer.getMainCamera().getPosition();
		List<Light> found = new ArrayList<>();
		for (Player player : client.level.players()) {
			InteractionHand hand = player.isSpectator() || player.isRemoved() ? null : FlashlightItem.lit(player);
			if (hand != null) {
				Light light = lights.computeIfAbsent(player.getId(), id -> new Light(player));
				light.item = (FlashlightItem) player.getItemInHand(hand).getItem();
				light.arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
				if (light.holder == player && player.getEyePosition().closerThan(camera, light.item.range() + 64)) {
					found.add(light);
				}
			}
		}
		if (found.size() > MAX_LIGHTS) {
			found.sort(Comparator.comparingDouble(light -> light.holder.distanceToSqr(camera)));
			found = new ArrayList<>(found.subList(0, MAX_LIGHTS));
		}
		if (lights.size() > found.size()) {
			List<Light> kept = found;
			lights.values().removeIf(light -> {
				if (kept.contains(light)) {
					return false;
				}
				light.close();
				return true;
			});
		}
		for (Light light : found) {
			light.place(client, 1);
			light.trace(client.level, ticks);
		}
		near = found;
		meshes.tick(client.level, near);
	}

	/** Before anything of a frame is looked up: where the lights are now. */
	void prepare(Minecraft client) {
		if (near.isEmpty() || client.level != level) {
			return;
		}
		daylight = LampEffects.daylight(client);
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		near.forEach(light -> light.place(client, partial));
	}

	/** The light on an entity. Whoever holds a flashlight gets a little of its light, too. */
	public int light(int packed, Entity entity, float partial) {
		if (near.isEmpty()) {
			return packed;
		}
		for (Light light : near) {
			if (light.holder == entity && LightTexture.block(packed) < HOLDER_LIGHT) {
				packed = LightTexture.pack(HOLDER_LIGHT, LightTexture.sky(packed));
			}
		}
		return light(packed, entity.getPosition(partial).add(0, entity.getBbHeight() / 2, 0));
	}

	/** The light on something that is drawn with one brightness, like an entity: at least as bright as the flashlights make it. */
	public int light(int packed, Vec3 at) {
		if (near.isEmpty()) {
			return packed;
		}
		double most = 0;
		for (Light light : near) {
			Vec3 ray = at.subtract(light.origin);
			double distance = ray.length();
			double along = ray.dot(light.axis);
			if (distance >= light.item.range() || along <= 0.3) {
				continue;
			}
			double off = Math.sqrt(Math.max(0, distance * distance - along * along)) / (along * Math.tan(light.item.halfAngle()) + 0.4);
			if (off < 1 && !isHidden(light, at)) {
				double far = distance / light.item.range();
				most = Math.max(most, (1 - off * off) * (1 - far * far));
			}
		}
		// Minecraft makes 1/3 of the full brightness from level 10.
		int block = (int) Math.round(15 * 4 * most / (1 + 3 * most));
		return block <= LightTexture.block(packed) ? packed : LightTexture.pack(block, LightTexture.sky(packed));
	}

	private static boolean isHidden(Light light, Vec3 at) {
		Shadows shadows = light.shadows;
		if (shadows == null) {
			return false;
		}
		Vec3 ray = at.subtract(shadows.origin);
		double along = ray.dot(shadows.axis);
		int x = Mth.floor((ray.dot(shadows.right) / (along * shadows.width) * 0.5 + 0.5) * GRID);
		int y = Mth.floor((ray.dot(shadows.up) / (along * shadows.width) * 0.5 + 0.5) * GRID);
		return along <= 0 || x < 0 || y < 0 || x >= GRID || y >= GRID || shadows.distances[y * GRID + x] + 0.6 < ray.length();
	}

	void drawSurfaces(Minecraft client, Vec3 camera, double drawn, @Nullable Frustum frustum) {
		if (near.isEmpty()) {
			return;
		}
		GpuBufferSlice transform = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrix(), new Vector4f(1, 1, 1, 1),
				Vec3.atLowerCornerOf(meshes.origin()).subtract(camera).toVector3f(), new Matrix4f(), 1);
		GpuTextureView blocks = client.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView();
		// In daylight that would hardly be seen.
		boolean clear = daylight < 0.95F && client.gameRenderer.getMainCamera().getFluidInCamera() == FogType.NONE;
		RenderTarget target = client.getMainRenderTarget();
		for (Light light : near) {
			boolean far = light.item.range() > NEAR && clear;
			List<FlashlightMeshes.Section> sections = meshes.find(light, frustum);
			if (sections.isEmpty() && !far) {
				continue;
			}
			write(client, light, camera, drawn);
			// First, so that it does not make what the surfaces add even brighter
			if (far) {
				drawFar(client, light, target, transform);
			}
			if (!sections.isEmpty()) {
				RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
				GpuBuffer index = indices.getBuffer(sections.stream().mapToInt(section -> section.indices).max().getAsInt());
				try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "fxwsib flashlight", target.getColorTextureView(), OptionalInt.empty(),
						OpaqueDepth.view(), OptionalDouble.empty())) {
					pass.setPipeline(ShaderPackCompat.active() ? LampRenderTypes.FLASHLIGHT_PACK : LampRenderTypes.FLASHLIGHT);
					RenderSystem.bindDefaultUniforms(pass);
					pass.setUniform("DynamicTransforms", transform);
					pass.setUniform("Flashlight", light.uniforms.currentBuffer());
					pass.bindSampler("Sampler0", blocks);
					pass.setIndexBuffer(index, indices.type());
					for (FlashlightMeshes.Section section : sections) {
						pass.setVertexBuffer(0, section.buffer);
						pass.drawIndexed(0, 0, section.indices, 1);
					}
				}
			}
			light.uniforms.rotate();
		}
	}

	private void drawFar(Minecraft client, Light light, RenderTarget target, GpuBufferSlice transform) {
		if (scene == null) {
			scene = new TextureTarget("fxwsib flashlight scene", target.width, target.height, false);
		} else if (scene.width != target.width || scene.height != target.height) {
			scene.resize(target.width, target.height);
		}
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		encoder.copyTextureToTexture(target.getColorTexture(), scene.getColorTexture(), 0, 0, 0, 0, 0, target.width, target.height);
		try (RenderPass pass = encoder.createRenderPass(() -> "fxwsib flashlight far", target.getColorTextureView(), OptionalInt.empty())) {
			pass.setPipeline(LampRenderTypes.FLASHLIGHT_FAR);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", transform);
			pass.setUniform("Flashlight", light.uniforms.currentBuffer());
			pass.bindSampler("SceneSampler", scene.getColorTextureView());
			pass.bindSampler("DepthSampler", OpaqueDepth.view());
			pass.bindSampler("LightSampler", client.gameRenderer.lightTexture().getTextureView());
			pass.draw(0, 3);
		}
	}

	private void write(Minecraft client, Light light, Vec3 camera, double drawn) {
		if (light.uniforms == null) {
			light.uniforms = new MappableRingBuffer(() -> "fxwsib flashlight", GpuBuffer.USAGE_MAP_WRITE | GpuBuffer.USAGE_UNIFORM, UNIFORM_SIZE);
		}
		boolean strong = light.item.range() > NEAR;
		Shadows shadows = light.shadows;
		try (GpuBuffer.MappedView view = RenderSystem.getDevice().createCommandEncoder().mapBuffer(light.uniforms.currentBuffer(), false, true)) {
			Std140Builder data = Std140Builder.intoBuffer(view.data());
			put(data, light.origin.subtract(camera), light.item.range());
			put(data, light.axis, Math.tan(light.item.halfAngle()));
			// Without light from the sky there is only the light everywhere in that dimension
			data.putVec4(COLOR[0], COLOR[1], COLOR[2], ShaderPackCompat.active() ? -1 : client.level.dimensionType().hasSkyLight() ? 15 : 0);
			data.putVec4(daylight, (float) drawn, strong ? (float) NEAR_START : 1000, strong ? (float) NEAR : 1001);
			if (shadows == null) {
				// Nothing is hidden from the eyes that hold the light. Of others nothing is known yet.
				data.putVec4(0, 0, 0, light.own ? 0 : -1);
				data.putVec4(0, 0, 0, strong ? 3.2F : 1.9F);
				return;
			}
			put(data, shadows.axis, shadows.width);
			put(data, shadows.right, strong ? 3.2F : 1.9F);
			put(data, shadows.up, 0);
			put(data, shadows.origin.subtract(camera), 0);
			for (int i = 0; i < shadows.distances.length; i += 4) {
				data.putVec4(shadows.distances[i], shadows.distances[i + 1], shadows.distances[i + 2], shadows.distances[i + 3]);
			}
		}
	}

	private static void put(Std140Builder data, Vec3 vector, double last) {
		data.putVec4((float) vector.x, (float) vector.y, (float) vector.z, (float) last);
	}

	/** What others see of a light in the air. In front of the own eyes it would only be a veil. */
	void drawBeams(Minecraft client, Vec3 camera) {
		if (!hasBeams()) {
			return;
		}
		List<Moving> beams = new ArrayList<>();
		List<Moving> glares = new ArrayList<>();
		for (Light light : near) {
			if (light.own) {
				continue;
			}
			boolean strong = light.item.range() > NEAR;
			float dark = 1 - daylight * 0.9F * client.level.getBrightness(LightLayer.SKY, BlockPos.containing(light.origin)) / 15;
			Vec3 from = light.origin.subtract(camera);
			double spread = Math.tan(light.item.halfAngle());
			if (light.shadows != null) {
				float[] values = new float[16];
				System.arraycopy(light.shadows.lengths, 0, values, 0, LENGTHS);
				values[12] = 0.08F;
				values[13] = (float) (spread * HAZE_WIDTH);
				values[14] = (float) Math.min(light.item.range(), HAZE_RANGE);
				// From inside, the haze would be a veil over everything.
				double along = -from.dot(light.axis);
				double off = along <= 0 ? 2 : from.add(light.axis.scale(along)).length() / (0.1 + along * spread);
				float strength = dark * (strong ? 0.2F : 0.13F) * (float) Mth.clamp(off - 0.4, 0.1, 1);
				Vector3f right = right(light.axis).toVector3f();
				Vector3f axis = light.axis.toVector3f();
				Vector3f up = right.cross(axis, new Vector3f());
				Matrix4f axes = new Matrix4f(right.x, right.y, right.z, 0, up.x, up.y, up.z, 0, axis.x, axis.y, axis.z, 0, 0, 0, 0, 1);
				Vector3f place = from.toVector3f();
				beams.add(new Moving(MovingLights.INSTANCE.beamMesh(), MovingLights.BEAM_QUADS, axes, new Vector4f(COLOR[0], COLOR[1], COLOR[2], strength),
						new Vec3(place.dot(right), place.dot(up), place.dot(axis)), new Matrix4f().set(values)));
			}
			// Brightest when it looks at the camera
			double distance = from.length();
			double front = -from.dot(light.axis) / distance;
			if (distance > 0.8 && front > 0) {
				double into = Math.max(0, 1 - Math.acos(Mth.clamp(front, -1, 1)) / (light.item.halfAngle() * 1.3));
				double size = 0.15 + 0.2 * front + into * into * (strong ? 1.6 + Math.min(distance, 100) * 0.06 : 0.6 + Math.min(distance, 60) * 0.03);
				Vec3 at = from.scale(1 - Math.min(0.5, 0.1 / distance));
				glares.add(new Moving(MovingLights.INSTANCE.glareMesh(), 1, null, new Vector4f(COLOR[0], COLOR[1], COLOR[2], (float) (0.35 * front + 0.6 * into) * (0.35F + 0.65F * dark)), at,
						new Matrix4f().m00((float) size)));
			}
		}
		LampMeshes.draw(LampRenderTypes.MOVING_BEAM, beams, null);
		LampMeshes.draw(LampRenderTypes.GLARE, glares, null);
	}
}
