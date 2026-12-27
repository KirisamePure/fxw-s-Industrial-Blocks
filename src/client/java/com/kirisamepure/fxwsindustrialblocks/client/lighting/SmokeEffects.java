package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampMeshes.Moving;
import com.kirisamepure.fxwsindustrialblocks.lighting.ExhaustVentBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlockEntity;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightTracer;
import com.kirisamepure.fxwsindustrialblocks.lighting.SmokeKind;
import com.kirisamepure.fxwsindustrialblocks.lighting.SmokeSize;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Steam and smoke. No particles: the puffs of a vent are one mesh that never changes, and the shader works out from the
 * time where each of them is. The processor only looks now and then what is above the vent and how bright it is there.
 */
public final class SmokeEffects {
	public static final SmokeEffects INSTANCE = new SmokeEffects();

	private static final ResourceLocation TEXTURE = IndustrialBlocks.id("textures/effect/smoke.png");
	private static final int INTERVAL = 10;
	/** Further away than this only half of the puffs are drawn. */
	private static final double HALF_DISTANCE = 64;
	private static final double OPEN = 1000;
	private static final int MAX_PUFFS = 64;

	private final Map<LampBlockEntity, Vent> vents = new IdentityHashMap<>();
	private final Map<Direction, GpuBuffer> puffs = new HashMap<>();
	private List<Vent> visible = List.of();
	private long ticks;

	private static final class Vent {
		private BlockState state;
		private Vec3 mouth;
		private AABB seen;
		private boolean known;
		/** How far smoke is blown away from a wall, and how high it can rise there. */
		private double jet;
		private double ceiling = OPEN;
		private boolean windy;
		private final Vector3f[] light = {new Vector3f(), new Vector3f(), new Vector3f()};
		private final Vector3f[] wanted = {new Vector3f(), new Vector3f(), new Vector3f()};

		private SmokeSize size() {
			return state.getValue(ExhaustVentBlock.SIZE);
		}

		private Direction facing() {
			return state.getValue(ExhaustVentBlock.FACING);
		}

		private double rise() {
			return facing() == Direction.UP ? size().height() : facing() == Direction.DOWN ? 0 : size().height() * 0.75;
		}

		private double viewDistance() {
			return switch (size()) {
				case SMALL -> 64;
				case MEDIUM -> 128;
				case LARGE -> 256;
			};
		}
	}

	private SmokeEffects() {
	}

	void add(LampBlockEntity lamp) {
		vents.put(lamp, new Vent());
	}

	void remove(LampBlockEntity lamp) {
		vents.remove(lamp);
	}

	boolean isEmpty() {
		return vents.isEmpty();
	}

	/** Vents drawn in the last frame, for tests. */
	public int drawn() {
		return visible.size();
	}

	void clear() {
		vents.values().forEach(vent -> vent.known = false);
		visible = List.of();
	}

	void tick(Minecraft client) {
		ticks++;
		Vec3 camera = client.gameRenderer.getMainCamera().getPosition();
		vents.forEach((entity, vent) -> {
			BlockState state = entity.getBlockState();
			BlockPos pos = entity.getBlockPos();
			if (state != vent.state && state.getBlock() instanceof ExhaustVentBlock) {
				vent.state = state;
				vent.known = false;
				Vec3 facing = Vec3.atLowerCornerOf(vent.facing().getUnitVec3i());
				vent.mouth = Vec3.atCenterOf(pos).add(facing.scale(0.5));
				double height = vent.size().height();
				double side = height * 0.45 + vent.size().end();
				vent.seen = new AABB(vent.mouth, vent.mouth.add(facing.scale(height * 0.35)).add(0, vent.rise(), 0)).inflate(side, vent.size().end(), side);
			}
			if (vent.state == null || !vent.state.getValue(ExhaustVentBlock.LIT) || !vent.mouth.closerThan(camera, vent.viewDistance())) {
				return;
			}
			if (!vent.known || Math.floorMod(ticks + pos.hashCode(), INTERVAL) == 0) {
				look(client.level, vent);
				if (!vent.known) {
					for (int i = 0; i < 3; i++) {
						vent.light[i].set(vent.wanted[i]);
					}
					vent.known = true;
				}
			}
			for (int i = 0; i < 3; i++) {
				vent.light[i].lerp(vent.wanted[i], 0.2F);
			}
		});
	}

	private static void look(ClientLevel level, Vent vent) {
		Vec3 facing = Vec3.atLowerCornerOf(vent.facing().getUnitVec3i());
		Vec3 up = new Vec3(0, 1, 0);
		Vec3 from = vent.mouth.add(facing.scale(0.02));
		vent.jet = vent.facing() == Direction.UP ? 0 : Math.max(0.1, free(level, from, facing, vent.size().height() * 0.35) - 0.3);
		Vec3 end = from.add(facing.scale(vent.jet));
		double above = free(level, vent.jet > 0 ? end : from, up, vent.rise() + 1);
		vent.ceiling = above > vent.rise() ? OPEN : Math.max(0.1, above - 0.4);
		vent.windy = level.getBrightness(LightLayer.SKY, BlockPos.containing(from)) > 7;
		double top = Math.min(vent.rise(), vent.ceiling);
		light(level, from, vent.wanted[0]);
		light(level, end.add(0, top * 0.35, 0), vent.wanted[1]);
		light(level, end.add(0, top * 0.85, 0), vent.wanted[2]);
	}

	private static double free(ClientLevel level, Vec3 from, Vec3 direction, double range) {
		LightTracer.Hit hit = LightTracer.trace(level, from, direction, range);
		return hit == null ? range : hit.distance();
	}

	/** Like the light on blocks, and that of the lamps in their colour. */
	private static void light(ClientLevel level, Vec3 at, Vector3f light) {
		BlockPos pos = BlockPos.containing(at);
		float day = Mth.clamp((level.getSkyDarken(1.0F) - 0.2F) / 0.8F, 0, 1);
		float sky = curve(level.getBrightness(LightLayer.SKY, pos)) * (0.12F + 0.88F * day);
		float block = curve(level.getBrightness(LightLayer.BLOCK, pos)) * 0.75F;
		light.set(sky * (0.8F + 0.2F * day) + block, sky * (0.88F + 0.12F * day) + block * 0.88F, sky + block * 0.7F).add(0.06F, 0.06F, 0.07F);
		LampEffects.INSTANCE.addLight(level, at, light);
		float most = Math.max(light.x, Math.max(light.y, light.z));
		if (most > 1) {
			light.div(most);
		}
	}

	private static float curve(int level) {
		float share = level / 15.0F;
		return share / (4 - 3 * share);
	}

	boolean findVisible(Vec3 camera, @Nullable Frustum frustum) {
		visible = new ArrayList<>();
		for (Vent vent : vents.values()) {
			if (vent.known && vent.state.getValue(ExhaustVentBlock.LIT) && vent.mouth.closerThan(camera, vent.viewDistance()) && (frustum == null || frustum.isVisible(vent.seen))) {
				visible.add(vent);
			}
		}
		return !visible.isEmpty();
	}

	void draw(Vec3 camera) {
		if (visible.isEmpty()) {
			return;
		}
		double time = LighthouseEffects.INSTANCE.time();
		visible.sort(Comparator.comparingDouble((Vent vent) -> vent.mouth.distanceToSqr(camera)).reversed());
		List<Moving> meshes = new ArrayList<>();
		for (Vent vent : visible) {
			SmokeSize size = vent.size();
			boolean steam = vent.state.getValue(ExhaustVentBlock.KIND) == SmokeKind.STEAM;
			int density = vent.state.getValue(ExhaustVentBlock.DENSITY);
			double distance = vent.mouth.distanceTo(camera);
			boolean half = distance > HALF_DISTANCE;
			int count = Math.min(MAX_PUFFS, (int) Math.round(9 * density * size.puffs()));
			float alpha = (steam ? 0.55F : 0.75F) * (0.7F + 0.1F * density) * (half ? 1.5F : 1) * (float) Mth.clamp((vent.viewDistance() - distance) / 16, 0, 1);
			double wind = vent.windy ? size.height() * (0.3 + 0.08 * Math.sin(time * 0.004)) : 0;
			double age = time / (size.ticks() * (steam ? 0.8 : 1.1)) + (vent.mouth.hashCode() & 255) / 255.0;
			Matrix4f values = new Matrix4f(
					vent.light[0].x, vent.light[0].y, vent.light[0].z, (float) (age % 1),
					vent.light[1].x, vent.light[1].y, vent.light[1].z, (float) vent.jet,
					vent.light[2].x, vent.light[2].y, vent.light[2].z, (float) vent.rise(),
					(float) size.start(), (float) size.end(), (float) wind, (float) vent.ceiling);
			double spread = size.height() * (vent.facing() == Direction.DOWN ? 0.35 : 0.08);
			Vector4f color = new Vector4f(steam ? 1 : 0.17F, alpha, steam ? 1.2F : 0.8F, (float) spread);
			meshes.add(new Moving(mesh(vent.facing()), half ? count / 2 : count, null, color, vent.mouth.subtract(camera), values));
		}
		LampMeshes.draw(LampRenderTypes.SMOKE, meshes, TEXTURE);
	}

	/** As many puffs as a vent can have. The first ones are always spread evenly over the time, however many are drawn. */
	private GpuBuffer mesh(Direction facing) {
		return puffs.computeIfAbsent(facing, side -> {
			RandomSource random = RandomSource.create(7);
			ByteBuffer data = ByteBuffer.allocateDirect(MAX_PUFFS * 4 * LampRenderTypes.SMOKE.getVertexFormat().getVertexSize()).order(ByteOrder.nativeOrder());
			for (int i = 0; i < MAX_PUFFS; i++) {
				float start = i * 0.618034F % 1;
				float turn = random.nextFloat();
				float away = 0.3F + 0.7F * random.nextFloat();
				byte size = (byte) random.nextInt(256);
				byte kind = (byte) random.nextInt(256);
				for (int corner = 0; corner < 4; corner++) {
					data.putFloat(start).putFloat(turn).putFloat(away);
					data.put((byte) (corner == 1 || corner == 2 ? 255 : 0)).put((byte) (corner >= 2 ? 255 : 0)).put(size).put(kind);
					data.put((byte) (side.getStepX() * 127)).put((byte) (side.getStepY() * 127)).put((byte) (side.getStepZ() * 127));
					data.position(Mth.roundToward(data.position(), 4));
				}
			}
			return LampMeshes.create("smoke", data.flip());
		});
	}
}
