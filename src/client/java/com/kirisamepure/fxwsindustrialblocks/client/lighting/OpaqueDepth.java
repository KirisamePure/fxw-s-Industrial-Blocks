package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;

/**
 * The depth of the picture before anything translucent was drawn. Beams are tested against it, so they are seen
 * through all blocks in the translucent layer, whichever mod they are from, and are not cut by clouds.
 */
final class OpaqueDepth {
	@Nullable
	private static RenderTarget copy;
	private static boolean captured;
	private static boolean inUse;

	private OpaqueDepth() {
	}

	static void capture() {
		RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
		if (copy == null) {
			copy = new TextureTarget("fxwsib opaque depth", main.width, main.height, true);
		} else if (copy.width != main.width || copy.height != main.height) {
			copy.resize(main.width, main.height);
		}
		copy.copyDepthFrom(main);
		captured = true;
	}

	/** Nothing needs it in this frame. */
	static void skip() {
		captured = false;
	}

	/** Of the finished opaque part of the picture: before anything translucent is drawn, that is still the original. */
	static GpuTextureView view() {
		if (!captured && !inUse) {
			return Minecraft.getInstance().getMainRenderTarget().getDepthTextureView();
		}
		return copy.getDepthTextureView();
	}

	static boolean isCaptured() {
		return captured;
	}

	/** Draws with the depth captured in this frame. */
	static void use(Runnable drawing) {
		captured = false;
		inUse = true;
		GpuTextureView before = RenderSystem.outputDepthTextureOverride;
		RenderSystem.outputDepthTextureOverride = copy.getDepthTextureView();
		try {
			drawing.run();
		} finally {
			inUse = false;
			RenderSystem.outputDepthTextureOverride = before;
		}
	}
}
