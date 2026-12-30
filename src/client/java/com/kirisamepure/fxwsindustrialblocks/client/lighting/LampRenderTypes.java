package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;

final class LampRenderTypes {
	private static final BlendFunction ADD = new BlendFunction(SourceFactor.SRC_ALPHA, DestFactor.ONE, SourceFactor.ZERO, DestFactor.ONE);

	/** In pixels: enough for shader packs that move the picture by up to half a pixel in each frame. */
	private static final float DEPTH_SLOPE = -1.5F;

	/** Multiplies what is already drawn by twice the colour: half grey changes nothing, textures stay visible. */
	static final RenderPipeline TINT = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
			.withLocation(IndustrialBlocks.id("pipeline/lamp_tint"))
			.withVertexShader(IndustrialBlocks.id("core/lamp_tint"))
			.withFragmentShader(IndustrialBlocks.id("core/lamp_tint"))
			.withSampler("DepthSampler")
			.withBlend(new BlendFunction(SourceFactor.DST_COLOR, DestFactor.SRC_COLOR, SourceFactor.ZERO, DestFactor.ONE))
			.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
			.withVertexFormat(DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.QUADS)
			.withDepthWrite(false)
			.withCull(true)
			.build());
	/** Adds white on top, where white lamps shine: they are so bright that textures fade. */
	static final RenderPipeline GLOW = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
			.withLocation(IndustrialBlocks.id("pipeline/lamp_glow"))
			.withVertexShader(IndustrialBlocks.id("core/lamp_tint"))
			.withFragmentShader(IndustrialBlocks.id("core/lamp_tint"))
			.withShaderDefine("GLOW")
			.withSampler("DepthSampler")
			.withBlend(new BlendFunction(SourceFactor.SRC_ALPHA, DestFactor.ONE, SourceFactor.ZERO, DestFactor.ONE))
			.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
			.withVertexFormat(DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.QUADS)
			.withDepthWrite(false)
			.withCull(true)
			.build());
	/** The beam of a lamp that does not move. */
	static final RenderPipeline HAZE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
			.withLocation(IndustrialBlocks.id("pipeline/lamp_haze"))
			.withVertexShader(IndustrialBlocks.id("core/lamp_haze"))
			.withFragmentShader(IndustrialBlocks.id("core/lamp_haze"))
			.withBlend(new BlendFunction(SourceFactor.SRC_ALPHA, DestFactor.ONE, SourceFactor.ZERO, DestFactor.ONE))
			.withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
			.withVertexFormat(DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.QUADS)
			.withDepthWrite(false)
			.withCull(false)
			.build());
	/** A block with its texture, as light falls on it: position relative to the lamp. */
	static final VertexFormat SURFACE_FORMAT = VertexFormat.builder().add("Position", VertexFormatElement.POSITION).add("UV0", VertexFormatElement.UV0)
			.add("Color", VertexFormatElement.COLOR).add("Normal", VertexFormatElement.NORMAL).padding(1).build();
	/** Surfaces around a lamp that moves or flashes. The shader works out where its light is now, the mesh stays the same. */
	static final RenderPipeline SURFACE = RenderPipelines.register(moving("lamp_surface", SURFACE_FORMAT)
			.withSampler("Sampler0")
			.withBlend(ADD)
			.withDepthBias(DEPTH_SLOPE, -10.0F)
			.build());
	/** Surfaces near a flashlight, lit by its shader. */
	static final RenderPipeline FLASHLIGHT = flashlight("flashlight", -0.25F);
	/** With a shader pack. Without one that much would show parts of hidden surfaces along edges, which strong light makes visible. */
	static final RenderPipeline FLASHLIGHT_PACK = flashlight("flashlight_pack", DEPTH_SLOPE);
	/** The rest of the picture, as far as a strong flashlight reaches. */
	static final RenderPipeline FLASHLIGHT_FAR = RenderPipelines.register(moving("flashlight_far", DefaultVertexFormat.EMPTY)
			.withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES)
			.withSampler("SceneSampler")
			.withSampler("DepthSampler")
			.withSampler("LightSampler")
			.withUniform("Flashlight", UniformType.UNIFORM_BUFFER)
			.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
			.withBlend(ADD)
			.build());
	/** A beam that moves. */
	static final RenderPipeline MOVING_BEAM = RenderPipelines.register(moving("lamp_beam", DefaultVertexFormat.POSITION_COLOR)
			.withBlend(ADD)
			.build());
	/** A round glow that always faces the camera. */
	static final RenderPipeline GLARE = RenderPipelines.register(moving("lamp_glare", DefaultVertexFormat.POSITION)
			.withBlend(ADD)
			.build());
	static final VertexFormat HALO_FORMAT = VertexFormat.builder().add("Position", VertexFormatElement.POSITION).add("UV0", VertexFormatElement.UV0)
			.add("Color", VertexFormatElement.COLOR).add("UV1", VertexFormatElement.UV1).add("Normal", VertexFormatElement.NORMAL).padding(1).build();
	/** The glow around lamps, all in one mesh. */
	static final RenderPipeline HALO = RenderPipelines.register(moving("lamp_halo", HALO_FORMAT)
			.withBlend(ADD)
			.build());
	/** All puffs from a vent. The shader moves them. */
	static final RenderPipeline SMOKE = RenderPipelines.register(moving("smoke", DefaultVertexFormat.POSITION_COLOR_NORMAL)
			.withSampler("Sampler0")
			.withBlend(BlendFunction.TRANSLUCENT)
			.build());
	/** Adds light: the beams of the lighthouse and the glare of all lamps. */
	static final RenderType BEAM = create("lamp_beam", RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
			.withBlend(new BlendFunction(SourceFactor.SRC_ALPHA, DestFactor.ONE, SourceFactor.ZERO, DestFactor.ONE)));

	/** Adds a surface once more in its own texture, as bright as the light on it: what real light does. */
	static final RenderType LIT_SURFACE = RenderType.create(IndustrialBlocks.MOD_ID + ":lit_surface", 1 << 16,
			RenderPipelines.register(RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
					.withLocation(IndustrialBlocks.id("pipeline/lit_surface"))
					.withBlend(new BlendFunction(SourceFactor.SRC_ALPHA, DestFactor.ONE, SourceFactor.ZERO, DestFactor.ONE))
					.withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
					.withDepthBias(DEPTH_SLOPE, -10.0F)
					.withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
					.withDepthWrite(false)
					.withCull(false)
					.build()),
			RenderType.CompositeState.builder().setTextureState(RenderStateShard.BLOCK_SHEET_MIPPED).createCompositeState(false));

	private LampRenderTypes() {
	}

	private static RenderPipeline flashlight(String name, float slope) {
		return RenderPipelines.register(moving("flashlight", SURFACE_FORMAT)
				.withLocation(IndustrialBlocks.id("pipeline/" + name))
				.withSampler("Sampler0")
				.withUniform("Flashlight", UniformType.UNIFORM_BUFFER)
				.withBlend(ADD)
				.withDepthBias(slope, -10.0F)
				.build());
	}

	private static RenderPipeline.Builder moving(String name, VertexFormat format) {
		return RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
				.withLocation(IndustrialBlocks.id("pipeline/" + name))
				.withVertexShader(IndustrialBlocks.id("core/" + name))
				.withFragmentShader(IndustrialBlocks.id("core/" + name))
				.withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
				.withVertexFormat(format, VertexFormat.Mode.QUADS)
				.withDepthWrite(false)
				.withCull(false);
	}

	private static RenderType create(String name, RenderPipeline.Builder pipeline) {
		return RenderType.create(IndustrialBlocks.MOD_ID + ":" + name, 1 << 16,
				RenderPipelines.register(pipeline
						.withLocation(IndustrialBlocks.id("pipeline/" + name))
						.withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
						.withDepthWrite(false)
						.withCull(false)
						.build()),
				RenderType.CompositeState.builder().createCompositeState(false));
	}
}
