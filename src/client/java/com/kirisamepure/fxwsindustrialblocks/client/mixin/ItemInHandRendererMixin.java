package com.kirisamepure.fxwsindustrialblocks.client.mixin;

import com.kirisamepure.fxwsindustrialblocks.lighting.FlashlightItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandRendererMixin {
	/** Using an item lowers the hand for a moment. A switch is just pressed. */
	@Inject(method = "itemUsed", at = @At("HEAD"), cancellable = true)
	private void fxwsib$keepFlashlightUp(InteractionHand hand, CallbackInfo info) {
		if (Minecraft.getInstance().player.getItemInHand(hand).getItem() instanceof FlashlightItem) {
			info.cancel();
		}
	}
}
