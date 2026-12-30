package com.kirisamepure.fxwsindustrialblocks.client.mixin;

import com.kirisamepure.fxwsindustrialblocks.client.lighting.Flashlights;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Chests, signs and the like are not part of the surfaces that flashlights light up. */
@Mixin(BlockEntityRenderState.class)
abstract class BlockEntityRenderStateMixin {
	@Inject(method = "extractBase", at = @At("TAIL"))
	private static void fxwsib$addFlashlights(BlockEntity entity, BlockEntityRenderState state, ModelFeatureRenderer.CrumblingOverlay breaking, CallbackInfo info) {
		state.lightCoords = Flashlights.INSTANCE.light(state.lightCoords, Vec3.atCenterOf(state.blockPos));
	}
}
