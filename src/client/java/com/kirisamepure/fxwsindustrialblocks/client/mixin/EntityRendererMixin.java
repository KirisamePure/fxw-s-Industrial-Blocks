package com.kirisamepure.fxwsindustrialblocks.client.mixin;

import com.kirisamepure.fxwsindustrialblocks.client.lighting.Flashlights;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
abstract class EntityRendererMixin {
	@Inject(method = "getPackedLightCoords", at = @At("RETURN"), cancellable = true)
	private void fxwsib$addFlashlights(Entity entity, float partial, CallbackInfoReturnable<Integer> info) {
		int light = info.getReturnValueI();
		int lit = Flashlights.INSTANCE.light(light, entity, partial);
		if (lit != light) {
			info.setReturnValue(lit);
		}
	}
}
