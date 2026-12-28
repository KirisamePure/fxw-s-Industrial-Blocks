package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampMeshes.Moving;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlockEntity;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampHalo;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** The glow around lamps that shine to all sides. All of them are one mesh, however many there are. */
final class LampHalos {
	/** Sky light may arrive later than the lamp. */
	private static final int INTERVAL = 40;
	private static final double VIEW_DISTANCE = 192;

	private record Entry(LampHalo halo, float[] color, int sky, AABB box) {
	}

	private List<Entry> entries = List.of();
	private ByteBuffer data;
	private GpuBuffer buffer;
	private Vec3 origin = Vec3.ZERO;
	private boolean visible;
	private long ticks;

	void clear() {
		if (buffer != null) {
			buffer.close();
			buffer = null;
		}
		entries = List.of();
		data = null;
		visible = false;
	}

	int count() {
		return entries.size();
	}

	void tick(ClientLevel level, Map<LampBlockEntity, BlockState> lamps, boolean changed, Vec3 camera) {
		if (!changed && (++ticks % INTERVAL != 0 || entries.isEmpty())) {
			return;
		}
		List<Entry> found = new ArrayList<>();
		lamps.forEach((entity, state) -> {
			if (state == null || entity.getLevel() != level || !(state.getBlock() instanceof LampBlock block)) {
				return;
			}
			LampHalo halo = block.halo(level, state, entity.getBlockPos());
			if (halo != null && halo.strength() > 0) {
				Vec3 center = halo.center();
				found.add(new Entry(halo, block.style(state).haze, level.getBrightness(LightLayer.SKY, entity.getBlockPos()),
						new AABB(center, center).inflate(halo.radius(), halo.radius() + halo.halfLength(), halo.radius())));
			}
		});
		if (found.isEmpty()) {
			clear();
			return;
		}
		if (buffer == null || !camera.closerThan(origin, 1024)) {
			origin = Vec3.atLowerCornerOf(BlockPos.containing(camera));
		}
		entries = found;
		ByteBuffer mesh = mesh();
		if (buffer == null || !mesh.equals(data)) {
			if (buffer != null) {
				buffer.close();
			}
			data = mesh;
			buffer = LampMeshes.create("lamp halo", mesh.duplicate());
		}
	}

	private ByteBuffer mesh() {
		ByteBuffer mesh = ByteBuffer.allocateDirect(entries.size() * 4 * LampRenderTypes.HALO_FORMAT.getVertexSize()).order(ByteOrder.nativeOrder());
		for (Entry entry : entries) {
			LampHalo halo = entry.halo;
			Vec3 at = halo.center().subtract(origin);
			for (int corner = 0; corner < 4; corner++) {
				mesh.putFloat((float) at.x).putFloat((float) at.y).putFloat((float) at.z);
				mesh.putFloat(corner == 1 || corner == 2 ? 1 : -1).putFloat(corner >= 2 ? 1 : -1);
				mesh.put(LampMeshes.part(entry.color[0])).put(LampMeshes.part(entry.color[1])).put(LampMeshes.part(entry.color[2])).put(LampMeshes.part(halo.strength()));
				mesh.putShort((short) (halo.radius() * 256)).putShort((short) Mth.clamp(halo.halfLength() * 256, 0, Short.MAX_VALUE));
				mesh.put((byte) (entry.sky * 127 / 15)).put((byte) (halo.grounded() ? 127 : 0)).put((byte) 0).put((byte) 0);
			}
		}
		return mesh.flip();
	}

	/** @return whether there is anything to draw in this frame */
	boolean findVisible(Vec3 camera, @Nullable Frustum frustum) {
		visible = false;
		for (int i = 0; i < entries.size() && !visible; i++) {
			Entry entry = entries.get(i);
			visible = entry.halo.center().closerThan(camera, VIEW_DISTANCE) && (frustum == null || frustum.isVisible(entry.box));
		}
		return visible;
	}

	void draw(Vec3 camera, float daylight) {
		if (visible && buffer != null) {
			LampMeshes.draw(LampRenderTypes.HALO, List.of(new Moving(buffer, entries.size(), null, new Vector4f(daylight, 0, 0, 1), origin.subtract(camera), new Matrix4f())), null);
		}
	}
}
