package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.BiPredicate;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Keeps the light of the lamps on the graphics card, so that a frame only takes a few calls to draw it. */
final class LampMeshes {
	record Stored(GpuBuffer buffer, int indices, int hash, boolean glows, AABB box, BlockPos middle) {
	}

	/**
	 * One beam, with how bright it is now.
	 *
	 * @param soft how far in front of a surface it starts to fade. The beams of several lamps meet a wall in different
	 *             places, as one bright beam it would have a hard edge there.
	 */
	record Haze(GpuBuffer buffer, int quads, Vec3 origin, float strength, float soft) {
	}

	private final Map<Long, Stored> tints = new HashMap<>();
	private int quads;

	int quads() {
		return quads;
	}

	Set<Long> sections() {
		return tints.keySet();
	}

	void clear() {
		tints.values().forEach(stored -> stored.buffer.close());
		tints.clear();
		quads = 0;
	}

	void put(Map<Long, LampField.Mesh> meshes) {
		meshes.forEach((section, mesh) -> {
			Stored old = tints.get(section);
			if (old != null && mesh != null && old.hash == mesh.hash() && old.indices == mesh.quads() * 6) {
				return;
			}
			if (old != null) {
				tints.remove(section);
				old.buffer.close();
				quads -= old.indices / 6;
			}
			if (mesh != null) {
				tints.put(section, new Stored(upload(mesh), mesh.quads() * 6, mesh.hash(), glows(mesh),
						new AABB(Vec3.atLowerCornerOf(SectionPos.of(section).origin()), Vec3.atLowerCornerOf(SectionPos.of(section).origin().offset(16, 16, 16))).inflate(1),
						SectionPos.of(section).center()));
				quads += mesh.quads();
			}
		});
	}

	private static boolean glows(LampField.Mesh mesh) {
		for (int i = LampField.Mesh.STRIDE - 1; i < mesh.vertices().length; i += LampField.Mesh.STRIDE) {
			if (mesh.vertices()[i] > 0.01F) {
				return true;
			}
		}
		return false;
	}

	private static GpuBuffer upload(LampField.Mesh mesh) {
		float[] in = mesh.vertices();
		ByteBuffer data = ByteBuffer.allocateDirect(mesh.quads() * 4 * LampRenderTypes.TINT.getVertexFormat().getVertexSize()).order(ByteOrder.nativeOrder());
		for (int i = 0; i < in.length; i += LampField.Mesh.STRIDE) {
			data.putFloat(in[i]).putFloat(in[i + 1]).putFloat(in[i + 2]);
			data.put(part(in[i + 3] / 2)).put(part(in[i + 4] / 2)).put(part(in[i + 5] / 2)).put(part(in[i + 6]));
			// In place of the normal
			data.put((byte) Math.round(in[i + 7] * 127)).put((byte) 0).put((byte) 0);
			data.position(Mth.roundToward(data.position(), 4));
		}
		return create("lamp tint", data.flip());
	}

	static byte part(float value) {
		return (byte) Math.clamp(Math.round(value * 255), 0, 255);
	}

	static GpuBuffer create(String name, ByteBuffer data) {
		return RenderSystem.getDevice().createBuffer(() -> "fxwsib " + name, GpuBuffer.USAGE_VERTEX, data);
	}

	List<Stored> find(BiPredicate<AABB, BlockPos> visible) {
		List<Stored> found = new ArrayList<>();
		for (Stored stored : tints.values()) {
			if (visible.test(stored.box, stored.middle)) {
				found.add(stored);
			}
		}
		return found;
	}

	/**
	 * @param drawn how far away the world is drawn
	 * @param glow how strong the white is that is added
	 */
	void drawTints(List<Stored> stored, BlockPos origin, Vec3 camera, float daylight, double drawn, float glow) {
		draw(LampRenderTypes.TINT, stored, origin, camera, daylight, drawn, 0);
		draw(LampRenderTypes.GLOW, stored.stream().filter(Stored::glows).toList(), origin, camera, daylight, drawn, glow);
	}

	private static void draw(RenderPipeline pipeline, List<Stored> stored, BlockPos origin, Vec3 camera, float daylight, double drawn, float glow) {
		if (stored.isEmpty()) {
			return;
		}
		RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
		GpuBufferSlice transform = transform(new Vector4f(daylight, (float) drawn, glow, 1), Vec3.atLowerCornerOf(origin).subtract(camera));
		RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
		GpuBuffer index = indices.getBuffer(stored.stream().mapToInt(Stored::indices).max().getAsInt());
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "fxwsib lamp tint", target.getColorTextureView(), OptionalInt.empty())) {
			pass.setPipeline(pipeline);
			RenderSystem.bindDefaultUniforms(pass);
			pass.setUniform("DynamicTransforms", transform);
			pass.bindSampler("DepthSampler", OpaqueDepth.view());
			pass.setIndexBuffer(index, indices.type());
			for (Stored mesh : stored) {
				pass.setVertexBuffer(0, mesh.buffer);
				pass.drawIndexed(0, 0, mesh.indices, 1);
			}
		}
	}

	static void drawHaze(List<Haze> beams, Vec3 camera) {
		if (beams.isEmpty()) {
			return;
		}
		GpuBufferSlice[] transforms = beams.stream()
				.map(beam -> transform(new Vector4f(beam.soft, 0, 0, beam.strength), beam.origin.subtract(camera))).toArray(GpuBufferSlice[]::new);
		RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
		RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
		GpuBuffer index = indices.getBuffer(beams.stream().mapToInt(Haze::quads).max().getAsInt() * 6);
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "fxwsib lamp haze", target.getColorTextureView(), OptionalInt.empty())) {
			pass.setPipeline(LampRenderTypes.HAZE);
			RenderSystem.bindDefaultUniforms(pass);
			pass.bindSampler("DepthSampler", OpaqueDepth.view());
			pass.setIndexBuffer(index, indices.type());
			for (int i = 0; i < transforms.length; i++) {
				pass.setUniform("DynamicTransforms", transforms[i]);
				pass.setVertexBuffer(0, beams.get(i).buffer);
				pass.drawIndexed(0, 0, beams.get(i).quads * 6, 1);
			}
		}
	}

	private static GpuBufferSlice transform(Vector4f color, Vec3 offset) {
		return RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrix(), color,
				new Vector3f((float) offset.x, (float) offset.y, (float) offset.z), new Matrix4f(), 1);
	}
}
