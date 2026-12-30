package com.kirisamepure.fxwsindustrialblocks.client.misc;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.ShaderPackCompat;
import com.kirisamepure.fxwsindustrialblocks.misc.PipeBlock;
import com.kirisamepure.fxwsindustrialblocks.misc.PipeSize;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableMesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.model.BlockStateModel;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.SpriteGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Pipes are part of the chunk, so they cost nothing per frame. Every shape is only worked out once. */
public final class PipeModel extends WrapperBlockStateModel {
	private record Key(PipeSize size, boolean white, int arms, int joined, @Nullable Direction valve, boolean clamp, int mounts, int links, boolean shaded) {
	}

	private record Sprites(TextureAtlasSprite pipe, TextureAtlasSprite clamp, TextureAtlasSprite light) {
	}

	private final Map<Key, Mesh> meshes;
	private final Sprites sprites;

	private PipeModel(BlockStateModel particles, Map<Key, Mesh> meshes, Sprites sprites) {
		super(particles);
		this.meshes = meshes;
		this.sprites = sprites;
	}

	public static void register() {
		ModelLoadingPlugin.register(plugin -> {
			// Textures may be somewhere else after they are loaded again, then the old shapes are of no use.
			Map<Key, Mesh> meshes = new ConcurrentHashMap<>();
			plugin.modifyBlockModelAfterBake().register((model, context) -> {
				if (!(context.state().getBlock() instanceof PipeBlock pipe)) {
					return model;
				}
				SpriteGetter sprites = context.baker().sprites();
				String color = pipe.isWhite() ? "white" : "black";
				return new PipeModel(model, meshes, new Sprites(sprite(sprites, "pipe_" + color), sprite(sprites, "pipe_clamp_" + color), sprite(sprites, "pipe_clamp_white")));
			});
		});
	}

	private static TextureAtlasSprite sprite(SpriteGetter sprites, String name) {
		return sprites.get(new Material(TextureAtlas.LOCATION_BLOCKS, IndustrialBlocks.id("block/misc/" + name)), () -> "pipe");
	}

	@Override
	public void emitQuads(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cull) {
		PipeBlock pipe = (PipeBlock) state.getBlock();
		int arms = PipeBlock.arms(state);
		boolean clamp = state.getValueOrElse(PipeBlock.CLAMP, false);
		int mounts = 0;
		int links = 0;
		if (clamp) {
			for (Direction side : Direction.values()) {
				if ((arms & PipeBlock.bit(side)) != 0) {
					continue;
				}
				BlockPos place = pos.relative(side);
				BlockState next = level.getBlockState(place);
				if (next.getBlock() instanceof PipeBlock) {
					links |= next.getValueOrElse(PipeBlock.CLAMP, false) && PipeBlock.straight(PipeBlock.arms(next)) == PipeBlock.straight(arms) ? PipeBlock.bit(side) : 0;
				} else if (next.isFaceSturdy(level, place, side.getOpposite(), SupportType.CENTER)) {
					mounts |= PipeBlock.bit(side);
				}
			}
		}
		Key key = new Key(pipe.size(), pipe.isWhite(), arms, PipeBlock.joined(level, pos, state), PipeBlock.valve(state), clamp, mounts, links, !ShaderPackCompat.active());
		meshes.computeIfAbsent(key, this::build).outputTo(emitter);
	}

	private Mesh build(Key key) {
		MutableMesh mesh = Renderer.get().mutableMesh();
		new PipeShape(mesh.emitter(), key.size, key.shaded).build(sprites.pipe, sprites.clamp, sprites.light, key.arms, key.joined, key.valve, key.clamp, key.mounts, key.links);
		return mesh.immutableCopy();
	}

	@Override
	public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return null;
	}
}
