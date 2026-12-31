package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.BlockQuads.Quad;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampMeshes.Moving;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBeam;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlockEntity;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampColor;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampLightBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampStyle;
import com.kirisamepure.fxwsindustrialblocks.lighting.Lighthouses;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightTracer;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightTracer.Hit;
import com.kirisamepure.fxwsindustrialblocks.lighting.ObstructionLightBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.SearchlightBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.WarningLightBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Lights that turn or flash, but always in the same way: everything they can ever shine on is looked up once in the
 * background and stays on the graphics card. A frame only has to tell where the beam points now.
 */
public final class MovingLights {
	public static final MovingLights INSTANCE = new MovingLights();

	private static final int SEGMENTS = 24;
	private static final int RINGS = 10;
	/** Places around a beam where its length is known. The shader takes this many. */
	private static final int LENGTHS = 12;
	static final int BEAM_QUADS = SEGMENTS * RINGS;
	private static final int MAX_QUADS = 12000;
	/** Ticks until a light is looked at again, if blocks around it keep changing. */
	private static final int INTERVAL = 40;
	private static final double WARNING_SPREAD = 21;
	/** Light of a warning light that does not come from its beams, but from the lit dome. */
	private static final float WARNING_GLOW = 0.07F;
	private static final float[] RED = {1.0F, 0.09F, 0.04F};

	private final Map<LampBlockEntity, Light> lights = new IdentityHashMap<>();
	private List<Lighthouses.Entry> distant = List.of();
	private List<Light> visible = List.of();
	private long ticks;
	private GpuBuffer beam;
	private GpuBuffer glare;

	/** Where a light is and all it can do, without what it does at the moment. */
	private record Shape(BlockPos pos, Vec3 origin, Vec3 pole, double range, double halfAngle, double start, double from, double to, double step, boolean twoBeams, BlockState state) {
		private static Shape of(BlockPos pos, BlockState state) {
			if (state.getBlock() instanceof SearchlightBlock) {
				double half = state.getValue(SearchlightBlock.SWEEP).degrees() / 2.0;
				return new Shape(pos, SearchlightBlock.beam(state, pos, 0).origin(), new Vec3(0, 1, 0), SearchlightBlock.RANGE, Math.toRadians(SearchlightBlock.HALF_ANGLE), 0.25, -half, half, 1,
						false, state.setValue(LampBlock.COLOR, LampColor.WHITE));
			}
			Direction facing = state.getValue(WarningLightBlock.FACING);
			Vec3 pole = Vec3.atLowerCornerOf(facing.getUnitVec3i());
			Vec3 origin = Vec3.atCenterOf(pos).subtract(pole.scale(1.5 / 16));
			BlockState plain = state.getBlock().defaultBlockState().setValue(WarningLightBlock.FACING, facing);
			return state.getBlock() instanceof WarningLightBlock
					? new Shape(pos, origin, pole, WarningLightBlock.RANGE, Math.toRadians(WARNING_SPREAD), 0.12, 0, 360, 3, true, plain)
					: new Shape(pos, origin, pole, ObstructionLightBlock.RANGE, Math.PI, 0, 0, 0, 1, false, plain);
		}

		private boolean allAround() {
			return halfAngle >= Math.PI;
		}

		/** The haze is narrower than the light on surfaces. */
		private double hazeWidth() {
			return twoBeams ? 0.5 : 0.8;
		}

		/** The beam after it has turned by some degrees. */
		private LampBeam beam(double degrees) {
			if (state.getBlock() instanceof SearchlightBlock) {
				return SearchlightBlock.beam(state, pos, degrees);
			}
			Vec3 side = Math.abs(pole.y) > 0.5 ? new Vec3(0, 0, 1) : new Vec3(0, 1, 0);
			Vec3 other = pole.cross(side);
			double turn = Math.toRadians(degrees);
			Vec3 axis = side.scale(Math.cos(turn)).add(other.scale(Math.sin(turn)));
			return new LampBeam(pos, origin, axis, pole.cross(axis), pole, halfAngle, range, 0);
		}

		/** Whether a beam ever gets there. */
		private boolean reaches(Vec3 point, double margin) {
			Vec3 ray = point.subtract(origin);
			double distance = ray.length();
			if (distance > range + margin) {
				return false;
			}
			if (allAround() || twoBeams || distance < margin + 1) {
				return true;
			}
			double wide = halfAngle + (start + margin) / distance;
			double height = Math.asin(Mth.clamp(ray.dot(pole) / distance, -1, 1)) - Math.asin(beam(0).axis().dot(pole));
			if (Math.abs(height) > wide) {
				return false;
			}
			if (to - from >= 360) {
				return true;
			}
			Vec3 middle = beam((from + to) / 2).axis();
			double turned = Math.abs(Mth.wrapDegrees(Math.toDegrees(Math.atan2(-ray.x, ray.z) - Math.atan2(-middle.x, middle.z))));
			// Closer to the pole the same beam covers more of the circle.
			double flat = Math.max(0.05, Math.hypot(ray.x, ray.z) / distance);
			return turned < (to - from) / 2 + Math.toDegrees(wide / flat);
		}
	}

	private record Built(ByteBuffer surfaces, int quads, float[][] lengths) {
	}

	private static final class Light {
		private BlockState state;
		private Shape shape;
		private AABB seen;
		private boolean changed = true;
		private long started = -INTERVAL;
		private CompletableFuture<Built> job;
		private GpuBuffer surfaces;
		private int quads;
		/** How far the beam gets, for each step it turns. */
		private float[][] lengths;

		private void close() {
			if (surfaces != null) {
				surfaces.close();
				surfaces = null;
			}
			if (job != null) {
				job.cancel(false);
				job = null;
			}
			quads = 0;
			lengths = null;
		}

		private boolean isOn() {
			return state.getBlock() instanceof SearchlightBlock ? SearchlightBlock.isSweeping(state) : state.getValue(WarningLightBlock.LIT);
		}
	}

	private record Face(BlockPos pos, Direction side, AABB box) {
		private Vec3 center() {
			boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
			return Vec3.atLowerCornerOf(pos).add(box.getCenter().with(side.getAxis(), positive ? box.max(side.getAxis()) : box.min(side.getAxis())));
		}
	}

	private MovingLights() {
	}

	void add(LampBlockEntity lamp) {
		lights.put(lamp, new Light());
	}

	void remove(LampBlockEntity lamp) {
		Light light = lights.remove(lamp);
		if (light != null) {
			light.close();
		}
	}

	boolean isEmpty() {
		return lights.isEmpty() && distant.isEmpty();
	}

	/** Number of faces that moving light can fall on, for tests. */
	public int litFaces() {
		return lights.values().stream().mapToInt(light -> light.quads).sum();
	}

	void clear() {
		lights.values().forEach(light -> {
			light.close();
			light.changed = true;
		});
		visible = List.of();
	}

	/** Blocks that only change their own light do not matter. */
	public void blockChanged(BlockPos pos, BlockState before, BlockState after) {
		if (lights.isEmpty() || (isLamp(before) || before.isAir()) && (isLamp(after) || after.isAir())) {
			return;
		}
		Vec3 at = Vec3.atCenterOf(pos);
		for (Light light : lights.values()) {
			light.changed |= light.shape != null && light.shape.reaches(at, 2);
		}
	}

	private static boolean isLamp(BlockState state) {
		return LampBlock.isInLight(state) || state.getBlock() instanceof LampLightBlock;
	}

	void chunkLoaded(ChunkPos chunk) {
		for (Light light : lights.values()) {
			if (light.shape != null) {
				Vec3 origin = light.shape.origin;
				double x = Mth.clamp(origin.x, chunk.getMinBlockX(), chunk.getMaxBlockX() + 1);
				double z = Mth.clamp(origin.z, chunk.getMinBlockZ(), chunk.getMaxBlockZ() + 1);
				light.changed |= Math.hypot(x - origin.x, z - origin.z) < light.shape.range;
			}
		}
	}

	void tick(Minecraft client) {
		ticks++;
		distant = LighthouseEffects.INSTANCE.distantLights(client.level);
		Vec3 camera = client.gameRenderer.getMainCamera().getPosition();
		lights.forEach((entity, light) -> {
			BlockState state = entity.getBlockState();
			if (state != light.state && state.getBlock() instanceof LampBlock) {
				light.state = state;
				Shape shape = Shape.of(entity.getBlockPos(), state);
				if (!shape.equals(light.shape)) {
					light.close();
					light.shape = shape;
					light.seen = new AABB(shape.origin, shape.origin).inflate(shape.range + 1);
					light.changed = true;
					light.started = -INTERVAL;
				}
			}
			if (light.job != null && light.job.isDone()) {
				finish(light);
			}
			if (light.shape != null && light.changed && light.job == null && ticks - light.started >= INTERVAL && light.isOn() && light.shape.origin.closerThan(camera, 160)) {
				light.changed = false;
				light.started = ticks;
				ClientLevel level = client.level;
				Shape shape = light.shape;
				light.job = CompletableFuture.supplyAsync(() -> build(level, shape), LampEffects.WORKER);
			}
		});
	}

	private static void finish(Light light) {
		CompletableFuture<Built> job = light.job;
		light.job = null;
		if (job.isCompletedExceptionally()) {
			// The world changed while it was being read. That is rare, so just look again.
			IndustrialBlocks.LOGGER.debug("A moving light is worked out again", job.exceptionNow());
			light.changed = true;
			return;
		}
		Built built = job.join();
		light.close();
		light.lengths = built.lengths;
		light.quads = built.quads;
		if (built.quads > 0) {
			light.surfaces = LampMeshes.create("moving light", built.surfaces);
		}
	}

	private static Built build(ClientLevel level, Shape shape) {
		Set<Face> faces = new HashSet<>();
		ArrayDeque<Face> open = new ArrayDeque<>();
		// Rays about half a block apart at the end
		double spacing = 0.55 / shape.range;
		if (shape.allAround() || shape.twoBeams) {
			// A warning light also shines a little between its beams.
			int rays = 2500;
			for (int i = 0; i < rays; i++) {
				double y = 1 - 2 * (i + 0.5) / rays;
				double flat = Math.sqrt(1 - y * y);
				look(level, shape, new Vec3(Math.cos(i * 2.399963) * flat, y, Math.sin(i * 2.399963) * flat), faces, open);
			}
		} else {
			int above = Mth.ceil(shape.halfAngle / spacing);
			int turns = Mth.ceil(Math.toRadians(shape.to - shape.from) / spacing);
			double spread = Math.tan(shape.halfAngle);
			for (int i = 0; i <= turns; i++) {
				LampBeam beam = shape.beam(Mth.lerp((double) i / turns, shape.from, shape.to));
				for (int j = -above; j <= above; j++) {
					look(level, shape, beam.axis().add(beam.up().scale(spread * j / above)).normalize(), faces, open);
				}
			}
		}
		// From each face to its neighbours, where rays meet a surface at a small angle
		Set<Face> tried = new HashSet<>();
		while (!open.isEmpty() && faces.size() < MAX_QUADS) {
			Face face = open.poll();
			for (Direction side : Direction.values()) {
				Face next = new Face(face.pos.relative(side), face.side, face.box);
				if (side.getAxis() != face.side.getAxis() && !faces.contains(next) && tried.add(next) && shape.reaches(next.center(), 0.8)) {
					look(level, shape, next.center().subtract(shape.origin).normalize(), faces, open);
				}
			}
		}
		List<Quad> quads = new ArrayList<>();
		List<Integer> sky = new ArrayList<>();
		Set<BlockPos> whole = new HashSet<>();
		Map<BlockPos, List<Quad>> known = new HashMap<>();
		for (Face face : faces) {
			boolean cube = face.box == LightTracer.CUBE && level.getBlockState(face.pos).canOcclude();
			if (!cube && !whole.add(face.pos)) {
				continue;
			}
			int light = level.getBrightness(LightLayer.SKY, face.pos.relative(face.side));
			for (Quad quad : BlockQuads.uncovered(level, face.pos, known)) {
				if (cube ? quad.side() == face.side : quad.corners()[0].subtract(shape.origin).dot(quad.normal()) < 0) {
					quads.add(quad);
					sky.add(light);
				}
			}
		}
		ByteBuffer data = ByteBuffer.allocateDirect(Math.max(1, quads.size()) * 4 * LampRenderTypes.SURFACE_FORMAT.getVertexSize()).order(ByteOrder.nativeOrder());
		for (int i = 0; i < quads.size(); i++) {
			put(data, level, shape.origin, quads.get(i), sky.get(i));
		}
		float[][] lengths = null;
		if (!shape.allAround()) {
			lengths = new float[(int) Math.round((shape.to - shape.from) / shape.step) + 1][];
			for (int i = 0; i < lengths.length; i++) {
				lengths[i] = lengths(level, shape.beam(shape.from + i * shape.step), shape.hazeWidth());
			}
		}
		return new Built(data.flip(), quads.size(), lengths);
	}

	private static void look(ClientLevel level, Shape shape, Vec3 direction, Set<Face> faces, ArrayDeque<Face> open) {
		Hit hit = LightTracer.trace(level, shape.origin, direction, shape.range);
		if (hit != null) {
			Face face = new Face(hit.pos(), hit.side(), hit.box());
			if (faces.add(face)) {
				open.add(face);
			}
		}
	}

	private static float[] lengths(ClientLevel level, LampBeam beam, double width) {
		float[] lengths = new float[LENGTHS];
		for (int i = 0; i < LENGTHS; i++) {
			Vec3 direction = beam.direction(Math.cos(Math.PI * 2 * i / LENGTHS) * width, Math.sin(Math.PI * 2 * i / LENGTHS) * width);
			Hit hit = LightTracer.trace(level, beam.origin(), direction, beam.range());
			lengths[i] = (float) ((hit == null ? beam.range() : hit.distance()) * direction.dot(beam.axis()));
		}
		return lengths;
	}

	private static void put(ByteBuffer data, ClientLevel level, Vec3 origin, Quad quad, int sky) {
		Vec3 middle = quad.corners()[0].add(quad.corners()[2]).scale(0.5);
		for (int i = 0; i < 4; i++) {
			Vec3 corner = quad.corners()[i];
			// Just in front of the surface, or the surface itself would be in the way
			Vec3 ray = corner.lerp(middle, 0.1).add(quad.normal().scale(0.05)).subtract(origin);
			double distance = ray.length();
			boolean lit = LightTracer.trace(level, origin, ray.scale(1 / distance), distance - 0.02) == null;
			Vec3 at = corner.subtract(origin);
			data.putFloat((float) at.x).putFloat((float) at.y).putFloat((float) at.z).putFloat(quad.u()[i]).putFloat(quad.v()[i]);
			data.put(LampMeshes.part(quad.red())).put(LampMeshes.part(quad.green())).put(LampMeshes.part(quad.blue())).put(LampMeshes.part(sky / 15.0F));
			Vec3 normal = lit ? quad.normal().scale(127) : Vec3.ZERO;
			data.put((byte) Math.round(normal.x)).put((byte) Math.round(normal.y)).put((byte) Math.round(normal.z)).put((byte) 0);
		}
	}

	/** @return whether there is anything to draw in this frame */
	boolean findVisible(Minecraft client, Vec3 camera, @Nullable Frustum frustum) {
		visible = new ArrayList<>();
		for (Light light : lights.values()) {
			if (light.shape != null && light.isOn() && (light.shape.allAround() || light.shape.origin.closerThan(camera, light.shape.range + 144))
					&& (frustum == null || frustum.isVisible(light.seen))) {
				visible.add(light);
			}
		}
		return !visible.isEmpty() || !distant.isEmpty();
	}

	/** How far a light has turned now, in degrees. */
	private static double turned(Light light, double time) {
		return light.state.getBlock() instanceof SearchlightBlock ? light.state.getValue(SearchlightBlock.SWEEP).offset(time)
				: (time * light.state.getValue(WarningLightBlock.SPEED).turn() + (light.shape.pos.hashCode() & 7) * 45) % 360;
	}

	/** Where the head of a searchlight points now, in degrees like the yaw of an entity. */
	static double yaw(BlockState state) {
		return SearchlightBlock.yaw(state) + state.getValue(SearchlightBlock.SWEEP).offset(LighthouseEffects.INSTANCE.time());
	}

	private static float[] color(BlockState state) {
		if (state.getBlock() instanceof SearchlightBlock) {
			return (state.getValue(LampBlock.COLOR) == LampColor.WHITE ? LampStyle.WHITE : LampStyle.YELLOW).haze;
		}
		return state.getBlock() instanceof WarningLightBlock ? state.getValue(WarningLightBlock.COLOR).color() : RED;
	}

	void drawSurfaces(Vec3 camera, float daylight, double drawn) {
		double time = LighthouseEffects.INSTANCE.time();
		List<Moving> meshes = new ArrayList<>();
		for (Light light : visible) {
			Shape shape = light.shape;
			if (light.surfaces == null) {
				continue;
			}
			float[] color = color(light.state);
			float strength = shape.allAround() ? (float) ObstructionLightBlock.brightness(light.state, time) * 0.7F : light.state.getBlock() instanceof SearchlightBlock ? 1 : 0.95F;
			if (strength > 0.01F) {
				Vec3 axis = shape.allAround() ? Vec3.ZERO : shape.beam(turned(light, time)).axis();
				Matrix4f values = new Matrix4f(
						(float) axis.x, (float) axis.y, (float) axis.z, shape.allAround() ? 0 : (float) Math.tan(shape.halfAngle),
						(float) shape.start, (float) shape.range, shape.twoBeams ? 1 : 0, shape.twoBeams ? WARNING_GLOW : 0,
						0, 0, 0, 0,
						daylight, (float) drawn, 0, 0);
				meshes.add(new Moving(light.surfaces, light.quads, null, new Vector4f(color[0], color[1], color[2], 1).mul(shape.twoBeams ? 1.5F : 1.25F).setComponent(3, strength), shape.origin.subtract(camera), values));
			}
		}
		LampMeshes.draw(LampRenderTypes.SURFACE, meshes, TextureAtlas.LOCATION_BLOCKS);
	}

	void drawBeams(Minecraft client, Vec3 camera, float daylight) {
		if (visible.isEmpty() && distant.isEmpty()) {
			return;
		}
		double time = LighthouseEffects.INSTANCE.time();
		List<Moving> beams = new ArrayList<>();
		List<Moving> glares = new ArrayList<>();
		for (Light light : visible) {
			Shape shape = light.shape;
			float dark = 1 - daylight * 0.85F * client.level.getBrightness(LightLayer.SKY, shape.pos) / 15;
			if (shape.allAround()) {
				flash(glares, light.state, shape.origin, camera, time, dark);
				continue;
			}
			double turned = turned(light, time);
			LampBeam now = shape.beam(turned);
			beam(beams, glares, light, now, turned, camera, dark);
			if (shape.twoBeams) {
				LampBeam back = new LampBeam(now.lamp(), now.origin(), now.axis().scale(-1), now.right().scale(-1), now.up(), now.halfAngle(), now.range(), 0);
				beam(beams, glares, light, back, (turned + 180) % 360, camera, dark);
			}
		}
		for (Lighthouses.Entry entry : distant) {
			flash(glares, entry.state(), Vec3.atCenterOf(entry.pos()), camera, time, 1 - daylight * 0.85F);
		}
		LampMeshes.draw(LampRenderTypes.MOVING_BEAM, beams, null);
		LampMeshes.draw(LampRenderTypes.GLARE, glares, null);
	}

	private void beam(List<Moving> beams, List<Moving> glares, Light light, LampBeam now, double turned, Vec3 camera, float dark) {
		Shape shape = light.shape;
		float[] color = color(light.state);
		boolean search = !shape.twoBeams;
		Vec3 from = shape.origin.subtract(camera);
		Vec3 axis = now.axis();
		double spread = Math.tan(shape.halfAngle);
		if (light.lengths != null) {
			double at = Mth.clamp((turned - shape.from) / shape.step, 0, light.lengths.length - 1);
			int step = Math.min((int) at, light.lengths.length - 2);
			float[] one = light.lengths[step];
			float[] next = light.lengths[step + 1];
			float share = (float) (at - step);
			float[] values = new float[16];
			for (int i = 0; i < LENGTHS; i++) {
				values[i] = Mth.lerp(share, one[i], next[i]);
			}
			values[12] = search ? 0.22F : 0.08F;
			values[13] = (float) spread * (float) shape.hazeWidth();
			values[14] = (float) shape.range;
			// From inside, the haze would be a veil over everything.
			double along = -from.dot(axis);
			double off = along <= 0 ? 2 : from.add(axis.scale(along)).length() / (shape.start + along * spread);
			float strength = dark * (search ? 0.42F : 0.4F) * (float) Mth.clamp(0.25 + 0.75 * (off - 0.5), 0.25, 1);
			Matrix4f axes = new Matrix4f((float) now.right().x, (float) now.right().y, (float) now.right().z, 0, (float) now.up().x, (float) now.up().y, (float) now.up().z, 0,
					(float) axis.x, (float) axis.y, (float) axis.z, 0, 0, 0, 0, 1);
			beams.add(new Moving(beamMesh(), BEAM_QUADS, axes, new Vector4f(color[0], color[1], color[2], strength),
					new Vec3(from.dot(now.right()), from.dot(now.up()), from.dot(axis)), new Matrix4f().set(values)));
		}
		// Brightest when it looks at the camera
		double distance = from.length();
		double angle = Math.acos(Mth.clamp(-from.dot(axis) / distance, -1, 1));
		double into = Math.max(0, 1 - angle / (shape.halfAngle * (search ? 4 : 3)));
		double front = Math.max(0, -from.dot(axis) / distance);
		if (distance > 0.7 && front > 0) {
			double size = (search ? 0.6 : 0.35) + 0.4 * front + into * into * (1.2 + Math.min(distance, 100) * (search ? 0.09 : 0.05));
			glare(glares, from.add(axis.scale(search ? 0.3 : 0.2)), size, color, (float) (0.35 * front + 0.65 * into) * (0.35F + 0.65F * dark));
		}
	}

	/** Grows with the distance: a light on a chimney far away is still seen. */
	private void flash(List<Moving> glares, BlockState state, Vec3 at, Vec3 camera, double time, float dark) {
		Vec3 from = at.subtract(camera);
		double distance = from.length();
		float brightness = (float) ObstructionLightBlock.brightness(state, time);
		if (brightness > 0.01F && distance > 0.7) {
			float strength = brightness * (0.3F + 0.7F * dark);
			glare(glares, from, 0.9 + distance * 0.045, RED, strength);
		}
	}

	private void glare(List<Moving> glares, Vec3 from, double size, float[] color, float strength) {
		// In front of the lamp itself
		Vec3 at = from.scale(1 - Math.min(0.5, 0.45 / from.length()));
		glares.add(new Moving(glareMesh(), 1, null, new Vector4f(color[0], color[1], color[2], strength), at, new Matrix4f().m00((float) size)));
	}

	GpuBuffer beamMesh() {
		if (beam == null) {
			ByteBuffer data = ByteBuffer.allocateDirect(SEGMENTS * RINGS * 4 * LampRenderTypes.MOVING_BEAM.getVertexFormat().getVertexSize()).order(ByteOrder.nativeOrder());
			for (int i = 0; i < SEGMENTS; i++) {
				for (int ring = 0; ring < RINGS; ring++) {
					for (int corner = 0; corner < 4; corner++) {
						int segment = corner == 1 || corner == 2 ? i + 1 : i;
						double share = (double) (corner >= 2 ? ring + 1 : ring) / RINGS;
						double angle = Math.PI * 2 * segment / SEGMENTS;
						data.putFloat((float) Math.cos(angle)).putFloat((float) Math.sin(angle)).putFloat((float) (share * share));
						data.put((byte) (segment % SEGMENTS)).put((byte) 0).put((byte) 0).put((byte) 0);
					}
				}
			}
			beam = LampMeshes.create("moving beam", data.flip());
		}
		return beam;
	}

	GpuBuffer glareMesh() {
		if (glare == null) {
			ByteBuffer data = ByteBuffer.allocateDirect(4 * LampRenderTypes.GLARE.getVertexFormat().getVertexSize()).order(ByteOrder.nativeOrder());
			for (float[] corner : new float[][] {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
				data.putFloat(corner[0]).putFloat(corner[1]).putFloat(0);
			}
			glare = LampMeshes.create("glare", data.flip());
		}
		return glare;
	}
}
