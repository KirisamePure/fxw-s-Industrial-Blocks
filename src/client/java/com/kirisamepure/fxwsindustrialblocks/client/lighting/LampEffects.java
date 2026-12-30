package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampField.Source;
import com.kirisamepure.fxwsindustrialblocks.lighting.ExhaustVentBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBeam;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlockEntity;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampStyle;
import com.kirisamepure.fxwsindustrialblocks.lighting.LighthouseBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightTracer;
import com.kirisamepure.fxwsindustrialblocks.lighting.ObstructionLightBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.SearchlightBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.WarningLightBlock;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;

/**
 * What block light cannot do: colour, and the haze in the beam. Both are worked out in the background when something
 * near a lamp changes, and stay on the graphics card until then.
 */
public final class LampEffects {
	public static final LampEffects INSTANCE = new LampEffects();

	private static final double VIEW_DISTANCE = 256;
	/** Changes are collected for this many ticks: light arrives bit by bit. */
	private static final int INTERVAL = 10;
	/** How far the haze of a strong lamp reaches, if nothing is in the way. */
	private static final double HAZE_REACH = 56;
	/** How strong the white is that white lamps add to a surface. Shader packs make it brighter themselves. */
	private static final float GLOW = 0.2F;
	private static final float GLOW_SHADERS = 0.08F;
	private static final int MAX_HAZE_COPIES = 6;
	private static final double HAZE_SPREAD = 0.65;
	/** Strong lamps no further apart than this shine as one. */
	private static final double TOGETHER = 1.6;
	static final int SEGMENTS = 24;
	private static final double[] COS = new double[SEGMENTS];
	private static final double[] SIN = new double[SEGMENTS];
	static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
		Thread thread = new Thread(task, "fxwsib lamp light");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});

	static {
		for (int i = 0; i < SEGMENTS; i++) {
			COS[i] = Math.cos(Math.PI * 2 * i / SEGMENTS);
			SIN[i] = Math.sin(Math.PI * 2 * i / SEGMENTS);
		}
	}

	private final Map<LampBlockEntity, BlockState> lamps = new IdentityHashMap<>();
	private final Map<List<Lamp>, Group> groups = new HashMap<>();
	private final Set<Long> changedSections = ConcurrentHashMap.newKeySet();
	private final LampMeshes meshes = new LampMeshes();
	private final LampHalos halos = new LampHalos();
	private boolean lampsChanged;
	private long ticks;
	private long started;
	private ClientLevel level;
	private boolean shaders;
	private BlockPos origin = BlockPos.ZERO;
	private Job job;
	/** Sections to draw anew because a lamp there went on or off. */
	private Set<Long> touched = new HashSet<>();
	/** How the world was drawn in this frame. */
	private final Matrix4f worldView = new Matrix4f();
	private Frustum frustum;
	/** What can be seen in this frame */
	private List<LampMeshes.Stored> visibleTints = List.of();
	private List<Group> visibleBeams = List.of();
	private long frames;
	private long nanos;

	private record Lamp(LampBeam beam, LampStyle style, boolean floodlight) {
	}

	private record Job(CompletableFuture<Map<Long, LampField.Mesh>> result, List<Group> traced, Set<Long> sections) {
	}

	/** Lamps that stand together and shine the same way. */
	private static final class Group {
		private final List<Lamp> lamps;
		private final Source source;
		private final SectionBox reach;
		private final double radius;
		private float strength;
		private float drawnStrength;
		private boolean changed = true;
		private final AABB seen;
		private GpuBuffer haze;
		private int hazeQuads;
		private double[] hazeLengths;

		/** How many times the haze is drawn, each time from another lamp. */
		private int hazeCopies() {
			return source.style == LampStyle.WHITE ? Math.min(lamps.size(), MAX_HAZE_COPIES) : 1;
		}

		private Group(List<Lamp> lamps) {
			this.lamps = lamps;
			Lamp first = lamps.getFirst();
			Vec3 center = Vec3.ZERO;
			for (Lamp lamp : lamps) {
				center = center.add(lamp.beam.origin().scale(1.0 / lamps.size()));
			}
			double radius = 0;
			for (Lamp lamp : lamps) {
				radius = Math.max(radius, lamp.beam.origin().distanceTo(center));
			}
			this.radius = radius;
			LampBeam beam = first.beam;
			source = new Source(new LampBeam(beam.lamp(), center, beam.axis(), beam.right(), beam.up(), beam.halfAngle(), beam.range(), beam.level()), first.style, lamps.size());
			reach = SectionBox.of(source.beam);
			Vec3 end = center.add(beam.axis().scale(hazeReach(beam)));
			// The haze with its sides, and the glare in front of the lamps
			seen = new AABB(center, end).inflate(Math.tan(beam.halfAngle()) * HAZE_SPREAD * hazeReach(beam) + radius + 1.5);
		}

		private void close() {
			if (haze != null) {
				haze.close();
				haze = null;
			}
		}
	}

	private record SectionBox(int x0, int y0, int z0, int x1, int y1, int z1) {
		private static SectionBox of(LampBeam beam) {
			Vec3 from = beam.origin();
			AABB box = new AABB(from, from);
			if (beam.isAllAround()) {
				box = box.inflate(beam.range());
			}
			for (int i = 0; i < SEGMENTS; i++) {
				box = box.minmax(new AABB(from, from.add(beam.direction(COS[i], SIN[i]).scale(beam.range()))));
			}
			box = box.minmax(new AABB(from, from.add(beam.axis().scale(beam.range())))).inflate(16);
			return new SectionBox(Mth.floor(box.minX) >> 4, Mth.floor(box.minY) >> 4, Mth.floor(box.minZ) >> 4, Mth.floor(box.maxX) >> 4, Mth.floor(box.maxY) >> 4, Mth.floor(box.maxZ) >> 4);
		}

		private boolean contains(int x, int y, int z) {
			return x >= x0 && x <= x1 && y >= y0 && y <= y1 && z >= z0 && z <= z1;
		}
	}

	private LampEffects() {
	}

	public void add(LampBlockEntity lamp) {
		switch (lamp.getBlockState().getBlock()) {
			case LighthouseBlock lighthouse -> LighthouseEffects.INSTANCE.add(lamp);
			case ExhaustVentBlock vent -> SmokeEffects.INSTANCE.add(lamp);
			case WarningLightBlock warning -> MovingLights.INSTANCE.add(lamp);
			case ObstructionLightBlock obstruction -> MovingLights.INSTANCE.add(lamp);
			case SearchlightBlock searchlight -> {
				MovingLights.INSTANCE.add(lamp);
				lamps.put(lamp, null);
			}
			default -> lamps.put(lamp, null);
		}
	}

	public void remove(LampBlockEntity lamp) {
		LighthouseEffects.INSTANCE.remove(lamp);
		SmokeEffects.INSTANCE.remove(lamp);
		MovingLights.INSTANCE.remove(lamp);
		if (lamps.containsKey(lamp)) {
			lamps.remove(lamp);
			lampsChanged = true;
		}
	}

	/** Blocks or light in a section are different now. */
	public void sectionChanged(long section) {
		if (!lamps.isEmpty()) {
			changedSections.add(section);
		}
	}

	public void chunkLoaded(ChunkPos chunk) {
		MovingLights.INSTANCE.chunkLoaded(chunk);
		Flashlights.INSTANCE.chunkLoaded(chunk);
		for (Group group : groups.values()) {
			SectionBox box = group.reach;
			group.changed |= chunk.x >= box.x0 && chunk.x <= box.x1 && chunk.z >= box.z0 && chunk.z <= box.z1;
		}
	}

	/** Number of tinted faces, for tests. */
	public int litFaces() {
		return meshes.quads();
	}

	/** Number of lamps with a glow around them, for tests. */
	public int halos() {
		return halos.count();
	}

	/** Mean time in nanoseconds the lamps took from each frame since the last call, for tests. */
	public long frameTime() {
		long mean = frames == 0 ? 0 : nanos / frames;
		frames = 0;
		nanos = 0;
		return mean;
	}

	/** What the camera sees in this frame. */
	public void setFrustum(Frustum frustum) {
		this.frustum = frustum;
		Flashlights.INSTANCE.prepare(Minecraft.getInstance());
	}

	public void tick(Minecraft client) {
		ticks++;
		if (client.level != level || ShaderPackCompat.active() != shaders) {
			clear();
			level = client.level;
			shaders = ShaderPackCompat.active();
		}
		if (client.level == null || client.player == null) {
			return;
		}
		LighthouseEffects.INSTANCE.tick(client);
		MovingLights.INSTANCE.tick(client);
		SmokeEffects.INSTANCE.tick(client);
		Flashlights.INSTANCE.tick(client);
		finish();
		for (Map.Entry<LampBlockEntity, BlockState> entry : lamps.entrySet()) {
			BlockState state = entry.getKey().getBlockState();
			if (state != entry.getValue() && state.getBlock() instanceof LampBlock) {
				entry.setValue(state);
				lampsChanged = true;
			}
		}
		halos.tick(client.level, lamps, lampsChanged, client.gameRenderer.getMainCamera().getPosition());
		if (lampsChanged) {
			lampsChanged = false;
			group();
		}
		if (job == null && ticks - started >= INTERVAL || job == null && !touched.isEmpty()) {
			start(client);
		}
	}

	private void clear() {
		if (job != null) {
			job.result.cancel(false);
			job = null;
		}
		groups.values().forEach(Group::close);
		groups.clear();
		meshes.clear();
		halos.clear();
		MovingLights.INSTANCE.clear();
		SmokeEffects.INSTANCE.clear();
		Flashlights.INSTANCE.clear();
		changedSections.clear();
		touched.clear();
		lampsChanged = true;
	}

	/** Sorts all lamps into groups. Groups that are the same as before keep what is known about them. */
	private void group() {
		Map<List<Lamp>, Float> found = new HashMap<>();
		List<List<Lamp>> strong = new ArrayList<>();
		lamps.forEach((entity, state) -> {
			if (state == null || entity.getLevel() != level) {
				return;
			}
			LampBlock block = (LampBlock) state.getBlock();
			LampBeam beam = block.beam(state, entity.getBlockPos());
			if (beam == null) {
				return;
			}
			Lamp lamp = new Lamp(beam, block.style(state), block.isFloodlight());
			if (beam.range() <= 16) {
				found.put(List.of(lamp), block.strength(state));
				return;
			}
			List<Lamp> joined = new ArrayList<>(List.of(lamp));
			strong.removeIf(other -> {
				boolean near = other.getFirst().style == lamp.style && other.getFirst().beam.axis().equals(beam.axis())
						&& other.stream().anyMatch(one -> one.beam.origin().closerThan(beam.origin(), TOGETHER));
				if (near) {
					joined.addAll(other);
				}
				return near;
			});
			strong.add(joined);
		});
		for (List<Lamp> lamps : strong) {
			lamps.sort(java.util.Comparator.comparing(lamp -> lamp.beam.lamp()));
			found.put(List.copyOf(lamps), 1.0F);
		}
		groups.entrySet().removeIf(entry -> {
			if (found.containsKey(entry.getKey())) {
				return false;
			}
			touched.addAll(LampField.sections(entry.getValue().source));
			entry.getValue().close();
			return true;
		});
		found.forEach((lamps, strength) -> {
			Group group = groups.computeIfAbsent(lamps, Group::new);
			if (group.strength != strength) {
				group.strength = strength;
				touched.addAll(LampField.sections(group.source));
			}
		});
	}

	private void start(Minecraft client) {
		started = ticks;
		if (!changedSections.isEmpty()) {
			List<Long> sections = List.copyOf(changedSections);
			changedSections.removeAll(sections);
			for (Group group : groups.values()) {
				for (int i = 0; i < sections.size() && !group.changed; i++) {
					long section = sections.get(i);
					group.changed = group.reach.contains(SectionPos.x(section), SectionPos.y(section), SectionPos.z(section));
				}
			}
		}
		Vec3 camera = client.gameRenderer.getMainCamera().getPosition();
		if (!camera.closerThan(Vec3.atLowerCornerOf(origin), 1024)) {
			origin = BlockPos.containing(camera);
			groups.values().forEach(group -> group.changed = true);
		}
		List<Group> traced = new ArrayList<>();
		Map<Source, Float> strengths = new HashMap<>();
		for (Group group : groups.values()) {
			if (group.changed && group.source.beam.origin().closerThan(camera, VIEW_DISTANCE)) {
				group.changed = false;
				group.drawnStrength = group.strength;
				traced.add(group);
			}
			if (group.strength > 0) {
				strengths.put(group.source, Math.min(1, group.strength * 2));
			}
		}
		if (traced.isEmpty() && touched.isEmpty()) {
			return;
		}
		Set<Long> sections = touched;
		touched = new HashSet<>();
		LampField field = new LampField(level, shaders, origin, strengths);
		List<Source> sources = traced.stream().map(group -> group.source).toList();
		job = new Job(CompletableFuture.supplyAsync(() -> field.run(sources, sections), WORKER), traced, sections);
	}

	private void finish() {
		if (job == null || !job.result.isDone()) {
			return;
		}
		Job done = job;
		job = null;
		if (done.result.isCompletedExceptionally()) {
			// The world changed while it was being read. That is rare, so just look again.
			IndustrialBlocks.LOGGER.debug("Light of lamps is worked out again", done.result.exceptionNow());
			done.traced.forEach(group -> group.changed = true);
			touched.addAll(done.sections);
			touched.addAll(meshes.sections());
			return;
		}
		meshes.put(done.result.join());
		for (Group group : done.traced) {
			if (group.strength != group.drawnStrength) {
				touched.addAll(LampField.sections(group.source));
			}
			if (groups.get(group.lamps) != group) {
				// Removed while it was being worked out
				touched.addAll(LampField.sections(group.source));
			} else if (group.lamps.getFirst().floodlight && !java.util.Arrays.equals(group.hazeLengths, group.source.haze)) {
				group.close();
				group.hazeLengths = group.source.haze;
				buildHaze(group);
			}
		}
	}

	/** Where the haze ends along each segment of its side: at the ground, or where it has faded out. */
	static double[] haze(ClientLevel level, LampBeam beam) {
		double[] lengths = new double[SEGMENTS];
		double reach = hazeReach(beam);
		for (int i = 0; i < SEGMENTS; i++) {
			Vec3 side = around(beam.axis(), beam.right(), beam.up(), i, Math.tan(beam.halfAngle()) * HAZE_SPREAD);
			LightTracer.Hit hit = LightTracer.trace(level, beam.origin(), side.normalize(), reach * side.length());
			lengths[i] = hit == null ? reach : hit.distance() / side.length();
		}
		return lengths;
	}

	/** The beam of a searchlight. */
	private static boolean isNarrow(LampBeam beam) {
		return beam.halfAngle() < 0.2;
	}

	private static double hazeReach(LampBeam beam) {
		return isNarrow(beam) ? beam.range() : beam.range() > 16 ? HAZE_REACH : 2.2;
	}

	/** Everything solid is drawn now, nothing translucent yet. Without a shader pack this is the time to tint surfaces. */
	public void render(WorldRenderContext context) {
		if (isEmpty()) {
			return;
		}
		long start = System.nanoTime();
		frames++;
		Minecraft client = Minecraft.getInstance();
		findVisible(client);
		Vec3 camera = client.gameRenderer.getMainCamera().getPosition();
		boolean moving = MovingLights.INSTANCE.findVisible(client, camera, frustum) | SmokeEffects.INSTANCE.findVisible(camera, frustum) | halos.findVisible(camera, frustum);
		boolean pack = ShaderPackCompat.active();
		if (!moving && visibleBeams.isEmpty() && LighthouseEffects.INSTANCE.isEmpty() && !Flashlights.INSTANCE.hasBeams() && (visibleTints.isEmpty() && Flashlights.INSTANCE.isEmpty() || !pack)) {
			OpaqueDepth.skip();
		} else {
			OpaqueDepth.capture();
		}
		RenderSystem.getModelViewMatrix().mul(context.matrices().last().pose(), worldView);
		if (!pack && context.consumers() instanceof MultiBufferSource.BufferSource buffers) {
			surfaces(context.matrices().last(), buffers);
		}
		nanos += System.nanoTime() - start;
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
		long start = System.nanoTime();
		Matrix4fStack modelView = RenderSystem.getModelViewStack();
		modelView.pushMatrix();
		// Not just the rotation of the camera: Iris moves the bobbing of the view from the projection to here. Without it
		// the light would shake against the ground while walking.
		modelView.set(worldView);
		PoseStack.Pose pose = new PoseStack().last();
		MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
		OpaqueDepth.use(() -> {
			if (ShaderPackCompat.active()) {
				surfaces(pose, buffers);
			}
			beams(client, pose, buffers);
		});
		modelView.popMatrix();
		nanos += System.nanoTime() - start;
	}

	private void findVisible(Minecraft client) {
		Vec3 camera = client.gameRenderer.getMainCamera().getPosition();
		double drawn = drawnDistance(client);
		visibleTints = meshes.find((box, middle) -> box.getCenter().subtract(camera).horizontalDistance() < drawn + 12
				&& (frustum == null || frustum.isVisible(box)) && client.levelRenderer.isSectionCompiled(middle));
		visibleBeams = new ArrayList<>();
		for (Group group : groups.values()) {
			if (group.lamps.getFirst().floodlight && group.source.beam.origin().closerThan(camera, VIEW_DISTANCE) && (frustum == null || frustum.isVisible(group.seen))) {
				visibleBeams.add(group);
			}
		}
	}

	/** Adds the light of the lamps on something that floats in the air, in the colour of the lamps. */
	void addLight(ClientLevel level, Vec3 at, Vector3f light) {
		for (Group group : groups.values()) {
			LampBeam beam = group.source.beam;
			Vec3 ray = at.subtract(beam.origin());
			double distance = ray.length();
			if (group.strength <= 0 || distance >= beam.range() || distance < 0.1) {
				continue;
			}
			Vec3 direction = ray.scale(1 / distance);
			float amount = (float) beam.brightness(at, direction.scale(-1)) * group.strength;
			if (amount > 0.02F && LightTracer.trace(level, beam.origin(), direction, distance) == null) {
				light.add(group.source.style.haze[0] * amount, group.source.style.haze[1] * amount, group.source.style.haze[2] * amount);
			}
		}
	}

	private static double drawnDistance(Minecraft client) {
		return Math.min(client.options.getEffectiveRenderDistance() * 16 - 8, VIEW_DISTANCE);
	}

	private boolean isEmpty() {
		return lamps.isEmpty() && meshes.quads() == 0 && LighthouseEffects.INSTANCE.isEmpty() && MovingLights.INSTANCE.isEmpty() && SmokeEffects.INSTANCE.isEmpty()
				&& Flashlights.INSTANCE.isEmpty();
	}

	/** 0 at night, 1 at noon */
	static float daylight(Minecraft client) {
		return Mth.clamp((client.level.getSkyDarken(1.0F) - 0.2F) / 0.8F, 0, 1);
	}

	private void surfaces(PoseStack.Pose pose, MultiBufferSource.BufferSource buffers) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return;
		}
		Vec3 camera = client.gameRenderer.getMainCamera().getPosition();
		float daylight = daylight(client);
		LighthouseEffects.INSTANCE.drawSurfaces(client, pose, buffers, camera, daylight);
		meshes.drawTints(visibleTints, origin, camera, daylight, drawnDistance(client), ShaderPackCompat.active() ? GLOW_SHADERS : GLOW);
		MovingLights.INSTANCE.drawSurfaces(camera, daylight, drawnDistance(client));
		Flashlights.INSTANCE.drawSurfaces(client, camera, drawnDistance(client), frustum);
	}

	private void beams(Minecraft client, PoseStack.Pose pose, MultiBufferSource.BufferSource buffers) {
		Vec3 camera = client.gameRenderer.getMainCamera().getPosition();
		float daylight = daylight(client);
		SmokeEffects.INSTANCE.draw(camera);
		halos.draw(camera, daylight);
		MovingLights.INSTANCE.drawBeams(client, camera, daylight);
		Flashlights.INSTANCE.drawBeams(client, camera);
		LighthouseEffects.INSTANCE.drawBeams(client, pose, buffers, camera, daylight);
		VertexConsumer glares = buffers.getBuffer(LampRenderTypes.BEAM);
		List<LampMeshes.Haze> beams = new ArrayList<>();
		for (Group group : visibleBeams) {
			LampBeam beam = group.source.beam;
			double distance = beam.origin().distanceTo(camera);
			float strength = (float) Mth.clamp((VIEW_DISTANCE - distance) / 32, 0, 1) * darkness(client.level, beam, daylight);
			if (group.haze != null) {
				// White beams are so bright that a joined one would have a hard edge on walls. One from each lamp blurs it.
				int copies = group.hazeCopies();
				for (int i = 0; i < copies; i++) {
					Vec3 from = copies == 1 ? beam.origin() : group.lamps.get(i * group.lamps.size() / copies).beam.origin();
					beams.add(new LampMeshes.Haze(group.haze, group.hazeQuads, from, strength));
				}
			}
			for (Lamp lamp : group.lamps) {
				glare(glares, pose, lamp, camera, strength);
			}
		}
		buffers.endBatch(LampRenderTypes.BEAM);
		LampMeshes.drawHaze(beams, camera);
	}

	private static float darkness(ClientLevel level, LampBeam beam, float daylight) {
		return 1 - daylight * 0.9F * level.getBrightness(LightLayer.SKY, beam.lamp()) / 15;
	}

	/** Glare, stronger when looking into the lamp. */
	private static void glare(VertexConsumer buffer, PoseStack.Pose pose, Lamp lamp, Vec3 camera, float strength) {
		Vec3 from = lamp.beam.origin().subtract(camera);
		boolean strong = lamp.beam.range() > 16;
		Vec3 view = from.scale(-1);
		double into = view.normalize().dot(lamp.beam.axis());
		if (into > -0.1 && view.length() > 0.5) {
			glare(buffer, pose, from.add(view.normalize().scale(0.3)), (strong ? 1.3 : 0.4) * (0.45 + 0.55 * Math.max(0, into)), lamp.style.haze,
					(float) (lamp.style == LampStyle.WHITE ? 0.25 + 0.65 * Math.max(0, into) : 0.2 + 0.6 * Math.max(0, into)) * (0.35F + 0.65F * strength));
		}
	}

	/** The side of a cone of light, fading out along the beam. The shader fades it where it is seen edge-on. */
	private static void buildHaze(Group group) {
		LampBeam beam = group.source.beam;
		float[] color = group.source.style.haze;
		boolean strong = beam.range() > 16;
		double spread = Math.tan(beam.halfAngle()) * HAZE_SPREAD;
		double start = (group.hazeCopies() > 1 ? 0 : group.radius) + (strong ? 0.27 : 0.08);
		double reach = hazeReach(beam);
		int rings = strong ? 14 : 4;
		float alpha = group.source.style == LampStyle.WHITE ? Math.min(1, (isNarrow(beam) ? 0.4F : 0.22F) * group.lamps.size() / group.hazeCopies())
				: strong ? 0.17F * Math.min(2, 0.8F + 0.2F * group.lamps.size()) : 0.2F;
		group.hazeQuads = SEGMENTS * rings;
		ByteBuffer data = ByteBuffer.allocateDirect(group.hazeQuads * 4 * LampRenderTypes.HAZE.getVertexFormat().getVertexSize()).order(ByteOrder.nativeOrder());
		for (int i = 0; i < SEGMENTS; i++) {
			for (int ring = 0; ring < rings; ring++) {
				for (int corner = 0; corner < 4; corner++) {
					int segment = (corner == 1 || corner == 2 ? i + 1 : i) % SEGMENTS;
					double share = corner >= 2 ? ring + 1 : ring;
					double along = share * share / (rings * rings) * group.hazeLengths[segment];
					Vec3 at = around(beam.axis().scale(along), beam.right(), beam.up(), segment, start + along * spread);
					Vec3 normal = around(beam.axis().scale(-spread), beam.right(), beam.up(), segment, 1).normalize();
					data.putFloat((float) at.x).putFloat((float) at.y).putFloat((float) at.z);
					data.put(LampMeshes.part(color[0])).put(LampMeshes.part(color[1])).put(LampMeshes.part(color[2]));
					data.put(LampMeshes.part((float) (alpha * Math.pow(1 - along / reach, strong && !isNarrow(beam) ? 5 : 2))));
					data.put((byte) Math.round(normal.x * 127)).put((byte) Math.round(normal.y * 127)).put((byte) Math.round(normal.z * 127));
					data.position(Mth.roundToward(data.position(), 4));
				}
			}
		}
		group.haze = LampMeshes.create("lamp haze", data.flip());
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

	static Vec3 around(Vec3 center, Vec3 right, Vec3 up, int segment, double radius) {
		double x = COS[segment % SEGMENTS] * radius;
		double y = SIN[segment % SEGMENTS] * radius;
		return new Vec3(center.x + right.x * x + up.x * y, center.y + right.y * x + up.y * y, center.z + right.z * x + up.z * y);
	}

	static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Vec3 at, float[] color, float alpha) {
		buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(color[0], color[1], color[2], alpha);
	}
}
