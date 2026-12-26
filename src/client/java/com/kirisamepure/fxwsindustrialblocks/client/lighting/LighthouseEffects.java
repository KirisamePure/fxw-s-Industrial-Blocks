package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LightPool.Face;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBeam;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlockEntity;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampStyle;
import com.kirisamepure.fxwsindustrialblocks.lighting.LighthouseBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.Lighthouses;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightTracer;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightTracer.Hit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The turning beams of the lighthouse lamp. Every tick the block faces that the beams will sweep over are looked up,
 * every frame they are lit for the exact direction of the beams, so that the light glides over distant walls.
 */
public final class LighthouseEffects {
	public static final LighthouseEffects INSTANCE = new LighthouseEffects();

	private static final double SPREAD = Math.toRadians(1.8);
	private static final double START_RADIUS = 0.3;
	private static final double RAY_SPACING = Math.toRadians(0.4);
	/** Light that meets a surface at a smaller angle than this (as a sine) does not show. */
	private static final double GRAZING = 0.12;
	private static final int MAX_FACES = 2500;
	private static final float[] COLOR = LampStyle.WHITE.haze;

	/** In chunks that this client has. */
	private final Set<LampBlockEntity> loaded = Collections.newSetFromMap(new IdentityHashMap<>());
	/** Told by the server, for lamps too far away. */
	private List<Lighthouses.Entry> known = List.of();
	private ClientLevel knownLevel;
	private Map<BlockPos, Beams> lamps = Map.of();
	/** Follows the time of the world, but smoothly: the server corrects it every second, which would make the beams jerk. */
	private double time;

	private static final class Beams {
		private BlockState state;
		private Map<Face, Surface> surfaces = Map.of();
	}

	/** The quads of a block that make up one of its faces: positions, texture coordinates and colour. */
	private record Surface(List<Quad> quads, Vec3 normal, Vec3 center, int sky) {
	}

	private record Quad(Vec3[] corners, float[] u, float[] v, float red, float green, float blue) {
	}

	private LighthouseEffects() {
	}

	void add(LampBlockEntity lamp) {
		loaded.add(lamp);
	}

	void remove(LampBlockEntity lamp) {
		loaded.remove(lamp);
	}

	public void receive(ClientLevel level, List<Lighthouses.Entry> entries) {
		knownLevel = level;
		known = entries;
	}

	boolean isEmpty() {
		return lamps.isEmpty();
	}

	/** Number of faces the beams light up now, for tests. */
	public int litFaces() {
		return lamps.values().stream().mapToInt(beams -> beams.surfaces.size()).sum();
	}

	/** Direction of the first beam in degrees, like the yaw of an entity. */
	double yaw(BlockState state) {
		double partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		return state.getValue(LighthouseBlock.FACING).toYRot() + (time + partial) * LighthouseBlock.turn(state) % 360;
	}

	private static Vec3 origin(BlockPos pos) {
		return Vec3.atCenterOf(pos);
	}

	private static Vec3 direction(double yaw, double pitch) {
		return new Vec3(-Math.sin(yaw) * Math.cos(pitch), Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
	}

	void tick(Minecraft client) {
		double behind = client.level.getGameTime() - time;
		time += Math.abs(behind) > 20 ? behind : 1 + Mth.clamp(behind - 1, -0.05, 0.05);
		Map<BlockPos, BlockState> states = new HashMap<>();
		for (LampBlockEntity lamp : loaded) {
			if (lamp.getLevel() == client.level) {
				states.put(lamp.getBlockPos(), lamp.getBlockState());
			}
		}
		if (knownLevel == client.level) {
			for (Lighthouses.Entry entry : known) {
				if (!client.level.isLoaded(entry.pos())) {
					states.put(entry.pos(), entry.state());
				}
			}
		}
		Map<BlockPos, Beams> current = new HashMap<>();
		states.forEach((pos, state) -> {
			if (state.getBlock() instanceof LighthouseBlock && state.getValue(LighthouseBlock.ON)) {
				Beams beams = lamps.getOrDefault(pos, new Beams());
				beams.state = state;
				// All that the beams can meet until the next tick
				double sweep = Math.toRadians(LighthouseBlock.turn(state)) / 2 + Math.toRadians(0.1);
				double yaw = Math.toRadians(state.getValue(LighthouseBlock.FACING).toYRot() + time * LighthouseBlock.turn(state) % 360) + sweep;
				Map<Face, Surface> surfaces = new HashMap<>();
				trace(client, origin(pos), yaw, pitch(state), sweep, beams.surfaces, surfaces);
				trace(client, origin(pos), yaw + Math.PI, pitch(state), sweep, beams.surfaces, surfaces);
				beams.surfaces = surfaces;
				current.put(pos, beams);
			}
		});
		lamps = current;
	}

	private static double pitch(BlockState state) {
		return -Math.toRadians(state.getValue(LighthouseBlock.TILT));
	}

	private static void trace(Minecraft client, Vec3 origin, double yaw, double pitch, double sweep, Map<Face, Surface> old, Map<Face, Surface> found) {
		ArrayDeque<Face> open = new ArrayDeque<>();
		int across = Mth.ceil((SPREAD + sweep) / RAY_SPACING);
		int above = Mth.ceil(SPREAD / RAY_SPACING);
		for (int i = -across; i <= across; i++) {
			for (int j = -above; j <= above; j++) {
				visit(client, origin, direction(yaw + (SPREAD + sweep) * i / across, pitch + SPREAD * j / above), old, found, open);
			}
		}
		// From each face to its neighbours, as far as the beams reach
		Set<Face> tried = new HashSet<>();
		int limit = found.size() + MAX_FACES;
		while (!open.isEmpty() && found.size() < limit) {
			Face face = open.poll();
			Vec3 center = found.get(face).center;
			for (Direction side : Direction.values()) {
				Face next = new Face(face.pos().relative(side), face.side(), face.box());
				if (side.getAxis() != face.side().getAxis() && !found.containsKey(next) && tried.add(next)) {
					Vec3 ray = center.add(Vec3.atLowerCornerOf(side.getUnitVec3i())).subtract(origin);
					double distance = ray.length();
					double margin = SPREAD + (START_RADIUS + 0.8) / distance;
					double turned = Math.abs(Mth.wrapDegrees(Math.toDegrees(Math.atan2(-ray.x, ray.z) - yaw)));
					if (Math.abs(Math.asin(ray.y / distance) - pitch) < margin && Math.toRadians(turned) < margin + sweep) {
						visit(client, origin, ray.scale(1 / distance), old, found, open);
					}
				}
			}
		}
	}

	private static void visit(Minecraft client, Vec3 origin, Vec3 direction, Map<Face, Surface> old, Map<Face, Surface> found, ArrayDeque<Face> open) {
		Hit hit = LightTracer.trace(client.level, origin, direction, LighthouseBlock.RANGE, true);
		if (hit == null) {
			return;
		}
		Face face = new Face(hit.pos(), hit.side(), hit.box());
		// Light that only grazes a surface, like the ground far away, is not worth it.
		Vec3 normal = Vec3.atLowerCornerOf(face.side().getUnitVec3i());
		if (found.containsKey(face) || -normal.dot(direction) < GRAZING) {
			return;
		}
		Surface known = old.get(face);
		found.put(face, known != null ? known : surface(client, face, normal));
		open.add(face);
	}

	private static Surface surface(Minecraft client, Face face, Vec3 normal) {
		ClientLevel level = client.level;
		BlockPos pos = face.pos();
		BlockState state = level.getBlockState(pos);
		Vec3 corner = Vec3.atLowerCornerOf(pos);
		List<Quad> quads = new ArrayList<>();
		for (BlockModelPart part : client.getBlockRenderer().getBlockModel(state).collectParts(RandomSource.create(state.getSeed(pos)))) {
			for (Direction culled : new Direction[] {face.side(), null}) {
				for (BakedQuad quad : part.getQuads(culled)) {
					if (quad.direction() == face.side()) {
						quads.add(quad(client, level, state, pos, corner, quad));
					}
				}
			}
		}
		Vec3[] corners = face.corners();
		return new Surface(quads, normal, corners[0].add(corners[2]).scale(0.5), level.getBrightness(LightLayer.SKY, pos.relative(face.side())));
	}

	private static Quad quad(Minecraft client, ClientLevel level, BlockState state, BlockPos pos, Vec3 corner, BakedQuad quad) {
		Vec3[] corners = new Vec3[4];
		float[] u = new float[4];
		float[] v = new float[4];
		int[] data = quad.vertices();
		int stride = data.length / 4;
		for (int i = 0; i < 4; i++) {
			int at = i * stride;
			corners[i] = corner.add(Float.intBitsToFloat(data[at]), Float.intBitsToFloat(data[at + 1]), Float.intBitsToFloat(data[at + 2]));
			u[i] = Float.intBitsToFloat(data[at + 4]);
			v[i] = Float.intBitsToFloat(data[at + 5]);
		}
		int tint = quad.isTinted() ? client.getBlockColors().getColor(state, level, pos, quad.tintIndex()) : -1;
		return new Quad(corners, u, v, (tint >> 16 & 255) / 255.0F, (tint >> 8 & 255) / 255.0F, (tint & 255) / 255.0F);
	}

	void drawSurfaces(Minecraft client, PoseStack.Pose pose, MultiBufferSource.BufferSource buffers, Vec3 camera, float daylight) {
		if (lamps.isEmpty()) {
			return;
		}
		// Far away the fog hides the walls, so it has to hide the light on them too.
		double view = client.options.getEffectiveRenderDistance() * 16;
		double fog = Mth.clamp(view / 10, 4, 64);
		VertexConsumer lit = buffers.getBuffer(LampRenderTypes.LIT_SURFACE);
		lamps.forEach((pos, beams) -> {
			double yaw = Math.toRadians(yaw(beams.state));
			Vec3 origin = origin(pos);
			Vec3 front = direction(yaw, pitch(beams.state));
			Vec3 back = direction(yaw + Math.PI, pitch(beams.state));
			for (Surface surface : beams.surfaces.values()) {
				double away = surface.center.subtract(camera).horizontalDistance();
				float clear = (float) Mth.clamp((view - away) / fog, 0, 1);
				if (clear > 0) {
					Vec3 ray = surface.center.subtract(origin);
					surface(lit, pose, surface, origin, ray.dot(front) > ray.dot(back) ? front : back, camera, clear * (1 - daylight * 0.85F * surface.sky / 15));
				}
			}
		});
		buffers.endBatch(LampRenderTypes.LIT_SURFACE);
	}

	void drawBeams(Minecraft client, PoseStack.Pose pose, MultiBufferSource.BufferSource buffers, Vec3 camera, float daylight) {
		if (lamps.isEmpty()) {
			return;
		}
		VertexConsumer haze = buffers.getBuffer(LampRenderTypes.BEAM);
		lamps.forEach((pos, beams) -> {
			float dark = 1 - daylight * 0.85F * client.level.getBrightness(LightLayer.SKY, pos) / 15;
			double yaw = Math.toRadians(yaw(beams.state));
			beam(client, haze, pose, pos, yaw, pitch(beams.state), camera, dark);
			beam(client, haze, pose, pos, yaw + Math.PI, pitch(beams.state), camera, dark);
			lamp(haze, pose, origin(pos).subtract(camera), dark);
		});
		buffers.endBatch(LampRenderTypes.BEAM);
	}

	/** The lamp itself. It grows with the distance, so that it is a big spot of light from any distance. */
	private static void lamp(VertexConsumer buffer, PoseStack.Pose pose, Vec3 from, float strength) {
		double distance = from.length();
		if (distance > 1) {
			double size = 1.5 + distance * 0.17;
			float alpha = (float) Mth.clamp(0.45 + distance / 100, 0, 1) * (0.25F + 0.75F * strength);
			LampEffects.spot(buffer, pose, from.scale(1 - 0.6 / distance), size, COLOR, alpha);
		}
	}

	private static void surface(VertexConsumer buffer, PoseStack.Pose pose, Surface surface, Vec3 origin, Vec3 beam, Vec3 camera, float strength) {
		// Near the lamp the spot is smaller than a block, so faces are divided there.
		double radius = START_RADIUS + surface.center.subtract(origin).dot(beam) * Math.tan(SPREAD);
		int parts = radius < 0.6 ? 8 : radius < 1.2 ? 5 : radius < 2.5 ? 3 : 1;
		for (Quad quad : surface.quads) {
			for (int i = 0; i < parts; i++) {
				for (int j = 0; j < parts; j++) {
					corner(buffer, pose, surface, quad, (float) i / parts, (float) j / parts, origin, beam, camera, strength);
					corner(buffer, pose, surface, quad, (float) (i + 1) / parts, (float) j / parts, origin, beam, camera, strength);
					corner(buffer, pose, surface, quad, (float) (i + 1) / parts, (float) (j + 1) / parts, origin, beam, camera, strength);
					corner(buffer, pose, surface, quad, (float) i / parts, (float) (j + 1) / parts, origin, beam, camera, strength);
				}
			}
		}
	}

	private static void corner(VertexConsumer buffer, PoseStack.Pose pose, Surface surface, Quad quad, float s, float t, Vec3 origin, Vec3 beam, Vec3 camera, float strength) {
		Vec3 at = quad.corners[0].lerp(quad.corners[1], s).lerp(quad.corners[3].lerp(quad.corners[2], s), t);
		float u = Mth.lerp(t, Mth.lerp(s, quad.u[0], quad.u[1]), Mth.lerp(s, quad.u[3], quad.u[2]));
		float v = Mth.lerp(t, Mth.lerp(s, quad.v[0], quad.v[1]), Mth.lerp(s, quad.v[3], quad.v[2]));
		float light = (float) brightness(at.subtract(origin), surface.normal, beam) * strength;
		Vec3 seen = at.subtract(camera);
		buffer.addVertex(pose, (float) seen.x, (float) seen.y, (float) seen.z).setUv(u, v).setColor(quad.red * COLOR[0], quad.green * COLOR[1], quad.blue * COLOR[2], light);
	}

	private static double brightness(Vec3 ray, Vec3 normal, Vec3 beam) {
		double along = ray.dot(beam);
		if (along <= 0) {
			return 0;
		}
		double off = ray.subtract(beam.scale(along)).length() / (START_RADIUS + along * Math.tan(SPREAD));
		double facing = -normal.dot(beam);
		if (off >= 1 || facing <= GRAZING) {
			return 0;
		}
		double edge = 1 - off * off;
		double far = along / LighthouseBlock.RANGE;
		return edge * edge * (3 - 2 * edge) * Math.sqrt((facing - GRAZING) / (1 - GRAZING)) * (1 - 0.7 * far * far);
	}

	/** Each segment of the beam ends where it meets something, so light goes past an obstacle that covers a part of it. */
	private static double length(Minecraft client, LampBeam beam, int segment) {
		Vec3 direction = LampEffects.around(beam.axis(), beam.right(), beam.up(), segment, Math.tan(SPREAD) * 0.8).normalize();
		Hit hit = LightTracer.trace(client.level, beam.origin(), direction, LighthouseBlock.RANGE, true);
		return hit == null ? LighthouseBlock.RANGE : hit.distance();
	}

	/** From inside the beam its haze would be a grey veil over everything, with a hole in the middle. */
	private static float outside(Vec3 camera, Vec3 axis) {
		double along = camera.dot(axis);
		if (along <= 0) {
			return 1;
		}
		double off = camera.subtract(axis.scale(along)).length() / (START_RADIUS + along * Math.tan(SPREAD));
		return (float) Mth.clamp(0.2 + 0.8 * (off - 0.5), 0.2, 1);
	}

	private static void beam(Minecraft client, VertexConsumer buffer, PoseStack.Pose pose, BlockPos pos, double yaw, double pitch, Vec3 camera, float strength) {
		Vec3 origin = origin(pos);
		Vec3 axis = direction(yaw, pitch);
		Vec3 right = direction(yaw + Math.PI / 2, 0);
		LampBeam beam = new LampBeam(pos, origin, axis, right, right.cross(axis), SPREAD, LighthouseBlock.RANGE, 0);
		Vec3 from = origin.subtract(camera);
		// Never thinner than a few pixels, or the beam of a distant lighthouse would start as a broken line.
		double start = Math.max(0.2, from.length() * 0.002);
		LampEffects.cone(buffer, pose, beam, from, start, Math.tan(SPREAD), segment -> length(client, beam, segment), LighthouseBlock.RANGE, 20, COLOR, strength * 0.5F * outside(from.scale(-1), axis), 1);

		// A flash when the beam passes the camera, as seen from ships
		Vec3 view = from.scale(-1);
		double distance = view.length();
		if (distance > 1) {
			double angle = Math.acos(Mth.clamp(view.dot(axis) / distance, -1, 1));
			double flash = Math.max(0, 1 - angle / (SPREAD * 3));
			if (flash > 0) {
				LampEffects.spot(buffer, pose, from.add(view.scale(0.6 / distance)), 3 + distance * 0.2 * flash, COLOR, (float) flash * (0.3F + 0.7F * strength));
			}
		}
	}
}
