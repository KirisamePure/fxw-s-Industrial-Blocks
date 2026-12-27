package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.util.function.Predicate;

import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampColor;
import com.kirisamepure.fxwsindustrialblocks.lighting.SodiumLampBlock;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableMesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The head of the sodium lamp, tilted and round, which JSON models cannot do. Part of the chunk, so it costs nothing per frame. */
public final class LampHeadModel extends WrapperBlockStateModel {
	/** Left half: metal. Right half: from top to bottom reflector, yellow lens, white lens. */
	@SuppressWarnings("deprecation")
	private static final Material TEXTURE = new Material(TextureAtlas.LOCATION_BLOCKS, IndustrialBlocks.id("block/lighting/sodium_lamp"));

	private final BlockState state;
	private final TextureAtlasSprite sprite;
	private volatile Mesh head;

	private LampHeadModel(BlockStateModel hub, BlockState state, TextureAtlasSprite sprite) {
		super(hub);
		this.state = state;
		this.sprite = sprite;
	}

	public static void register() {
		ModelLoadingPlugin.register(plugin -> plugin.modifyBlockModelAfterBake().register((model, context) ->
				context.state().getBlock() instanceof SodiumLampBlock
						? new LampHeadModel(model, context.state(), context.baker().sprites().get(TEXTURE, () -> "high pressure sodium lamp")) : model));
	}

	@Override
	public void emitQuads(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cull) {
		super.emitQuads(emitter, level, pos, state, random, cull);
		// The renderer is only known once models are drawn.
		Mesh mesh = head;
		if (mesh == null) {
			mesh = build();
			head = mesh;
		}
		mesh.outputTo(emitter);
	}

	@Override
	public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return null;
	}

	private Mesh build() {
		// From here on the lamp shines towards positive z.
		Matrix4f transform = new Matrix4f().translate(0.5F, 0.5F, 0.5F)
				.rotateY((float) Math.toRadians(-state.getValue(LampBlock.FACING).toYRot()))
				.translate(0, 0, (float) SodiumLampBlock.JOINT)
				.rotateX((float) Math.toRadians(state.getValue(SodiumLampBlock.ANGLE).degrees()))
				.scale(1 / 16.0F);
		MutableMesh mesh = Renderer.get().mutableMesh();
		new Builder(mesh.emitter(), transform, sprite).head(state.getValue(LampBlock.COLOR) == LampColor.YELLOW);
		return mesh.immutableCopy();
	}

	private static final class Builder {
		private static final int SIDES = 12;

		private final QuadEmitter emitter;
		private final Matrix4f transform;
		private final TextureAtlasSprite sprite;
		private final Vector3f[] corners = new Vector3f[4];
		private final Vector3f[] normals = new Vector3f[4];
		private final float[] us = new float[4];
		private final float[] vs = new float[4];
		private int count;
		private boolean glowing;

		private Builder(QuadEmitter emitter, Matrix4f transform, TextureAtlasSprite sprite) {
			this.emitter = emitter;
			this.transform = transform;
			this.sprite = sprite;
		}

		/** Lengths in pixels, with the joint at 0. */
		private void head(boolean yellow) {
			// Ballast housing with cooling fins
			box(-2.5F, -2.5F, -3, 2.5F, 2.5F, 1);
			for (float z = -2.5F; z < 1; z += 1.25F) {
				box(-3, -3, z, 3, 3, z + 0.5F);
			}
			// Cone, rim and the reflector inside
			cone(2.2F, 1, 5.6F, 7, 0, 0, 0.5F, 0.5F, true);
			cone(6.1F, 7, 6.1F, 8, 0, 0.5F, 0.5F, 0.75F, true);
			cone(5.6F, 7, 6.1F, 7, 0, 0.5F, 0.5F, 0.75F, true);
			cone(5.6F, 8, 6.1F, 8, 0, 0.5F, 0.5F, 0.75F, false);
			cone(3.6F, 4.5F, 5.6F, 8, 0.5F, 0, 1, 0.25F, false);
			// Lens
			glowing = true;
			disc(4.6F, 6, yellow ? 0.25F : 0.625F, 0.375F);
		}

		/** Every fourth vertex completes a quad. */
		private void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz) {
			corners[count] = transform.transformPosition(x, y, z, new Vector3f());
			normals[count] = transform.transformDirection(nx, ny, nz, new Vector3f()).normalize();
			us[count] = u;
			vs[count] = v;
			if (++count < 4) {
				return;
			}
			count = 0;
			// Chunks only show the front of a quad
			Vector3f front = corners[2].sub(corners[0], new Vector3f()).cross(corners[3].sub(corners[1], new Vector3f()));
			boolean turned = front.dot(normals[0]) < 0;
			for (int i = 0; i < 4; i++) {
				int from = turned ? 3 - i : i;
				emitter.pos(i, corners[from]).normal(i, normals[from]).uv(i, us[from], vs[from]).color(i, -1);
			}
			emitter.spriteBake(sprite, MutableQuadView.BAKE_NORMALIZED);
			emitter.ambientOcclusion(TriState.FALSE).emissive(glowing).diffuseShade(!glowing);
			emitter.emit();
		}

		private static float sin(int side) {
			return (float) Math.sin(Math.PI * 2 * side / SIDES);
		}

		private static float cos(int side) {
			return (float) Math.cos(Math.PI * 2 * side / SIDES);
		}

		/** Side of a cone between two circles, seen from outside or from inside. */
		private void cone(float r0, float z0, float r1, float z1, float u0, float v0, float u1, float v1, boolean outside) {
			float length = (float) Math.hypot(r1 - r0, z1 - z0);
			float out = (z1 - z0) / length * (outside ? 1 : -1);
			float along = -(r1 - r0) / length * (outside ? 1 : -1);
			for (int i = 0; i < SIDES; i++) {
				float left = u0 + (u1 - u0) * i / SIDES;
				float right = u0 + (u1 - u0) * (i + 1) / SIDES;
				vertex(cos(i) * r0, sin(i) * r0, z0, left, v0, cos(i) * out, sin(i) * out, along);
				vertex(cos(i + 1) * r0, sin(i + 1) * r0, z0, right, v0, cos(i + 1) * out, sin(i + 1) * out, along);
				vertex(cos(i + 1) * r1, sin(i + 1) * r1, z1, right, v1, cos(i + 1) * out, sin(i + 1) * out, along);
				vertex(cos(i) * r1, sin(i) * r1, z1, left, v1, cos(i) * out, sin(i) * out, along);
			}
		}

		private void disc(float radius, float z, float v, float size) {
			for (int i = 0; i < SIDES; i += 2) {
				discVertex(0, 0, z, v, size);
				for (int side = i; side <= i + 2; side++) {
					discVertex(cos(side) * radius, sin(side) * radius, z, v, size, radius);
				}
			}
		}

		private void discVertex(float x, float y, float z, float v, float size) {
			discVertex(x, y, z, v, size, 1);
		}

		private void discVertex(float x, float y, float z, float v, float size, float radius) {
			vertex(x, y, z, 0.75F + x / radius * 0.24F, v + size * (0.5F + y / radius * 0.48F), 0, 0, 1);
		}

		private void box(float x0, float y0, float z0, float x1, float y1, float z1) {
			face(x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, 0, 0, -1);
			face(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1);
			face(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0);
			face(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0);
			face(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0);
			face(x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, 1, 0, 0);
		}

		private void face(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, float nx, float ny, float nz) {
			vertex(ax, ay, az, 0, 0.75F, nx, ny, nz);
			vertex(bx, by, bz, 0, 1, nx, ny, nz);
			vertex(cx, cy, cz, 0.5F, 1, nx, ny, nz);
			vertex(dx, dy, dz, 0.5F, 0.75F, nx, ny, nz);
		}
	}
}
