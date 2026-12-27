package com.kirisamepure.fxwsindustrialblocks.client.mixin;

import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampEffects;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
	@Inject(method = "prepareCullFrustum", at = @At("RETURN"))
	private void fxwsib$frustum(CallbackInfoReturnable<Frustum> info) {
		LampEffects.INSTANCE.setFrustum(info.getReturnValue());
	}
}
