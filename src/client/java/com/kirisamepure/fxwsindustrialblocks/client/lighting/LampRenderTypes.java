package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.RenderType;

final class LampRenderTypes {
	/** Multiplies what is already drawn by twice the vertex colour: half grey changes nothing, textures stay visible. */
	static final RenderType POOL = create("lamp_pool", RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
			.withBlend(new BlendFunction(SourceFactor.DST_COLOR, DestFactor.SRC_COLOR, SourceFactor.ZERO, DestFactor.ONE))
			.withDepthBias(-1.0F, -10.0F));
	/** Adds a little light on top, because multiplying leaves dark blocks such as asphalt dark. */
	static final RenderType GLOW = create("lamp_glow", RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
			.withBlend(new BlendFunction(SourceFactor.SRC_ALPHA, DestFactor.ONE, SourceFactor.ZERO, DestFactor.ONE))
			.withDepthBias(-1.0F, -10.0F));
	/** Adds light: the haze in the beam and the glare of the lamp. */
	static final RenderType BEAM = create("lamp_beam", RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
			.withBlend(new BlendFunction(SourceFactor.SRC_ALPHA, DestFactor.ONE, SourceFactor.ZERO, DestFactor.ONE)));

	private LampRenderTypes() {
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
