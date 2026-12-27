package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.util.List;
import java.util.function.Predicate;

import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampColor;
import com.kirisamepure.fxwsindustrialblocks.lighting.SearchlightBlock;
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
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The heads of the sodium lamp and the searchlight. Part of the chunk, so they cost nothing per frame. */
public final class LampHeadModel extends WrapperBlockStateModel {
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
				context.state().getBlock() instanceof SodiumLampBlock || context.state().getBlock() instanceof SearchlightBlock && !SearchlightBlock.isSweeping(context.state())
						? new LampHeadModel(model, context.state(), context.baker().sprites().get(LampHead.TEXTURE, () -> "lamp head")) : model));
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
		boolean yellow = state.getValue(LampBlock.COLOR) == LampColor.YELLOW;
		MutableMesh mesh = Renderer.get().mutableMesh();
		Matrix4f middle = new Matrix4f().translate(0.5F, 0.5F, 0.5F);
		if (state.getBlock() instanceof SearchlightBlock) {
			middle.translate(0, (float) SearchlightBlock.JOINT, 0).rotateY((float) Math.toRadians(-SearchlightBlock.yaw(state)));
			emit(mesh.emitter(), LampHead.yoke(), new Matrix4f(middle).scale(1 / 16.0F));
			emit(mesh.emitter(), LampHead.searchlight(yellow, state.getValue(SearchlightBlock.ON)),
					middle.rotateX((float) Math.toRadians(state.getValue(SearchlightBlock.ANGLE).down())).scale(1 / 16.0F));
		} else {
			emit(mesh.emitter(), LampHead.sodium(yellow), middle.rotateY((float) Math.toRadians(-state.getValue(LampBlock.FACING).toYRot()))
					.translate(0, 0, (float) SodiumLampBlock.JOINT)
					.rotateX((float) Math.toRadians(state.getValue(SodiumLampBlock.ANGLE).degrees()))
					.scale(1 / 16.0F));
		}
		return mesh.immutableCopy();
	}

	private void emit(QuadEmitter emitter, List<LampHead.Quad> quads, Matrix4f transform) {
		for (LampHead.Quad quad : quads) {
			for (int i = 0; i < 4; i++) {
				emitter.pos(i, transform.transformPosition(quad.corners()[i], new Vector3f()))
						.normal(i, transform.transformDirection(quad.normals()[i], new Vector3f()).normalize()).uv(i, quad.us()[i], quad.vs()[i]).color(i, -1);
			}
			emitter.spriteBake(sprite, MutableQuadView.BAKE_NORMALIZED);
			emitter.ambientOcclusion(TriState.FALSE).emissive(quad.glowing()).diffuseShade(!quad.glowing());
			emitter.emit();
		}
	}
}
