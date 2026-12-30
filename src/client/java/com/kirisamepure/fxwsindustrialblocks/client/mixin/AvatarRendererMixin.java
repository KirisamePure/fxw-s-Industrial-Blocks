package com.kirisamepure.fxwsindustrialblocks.client.mixin;

import com.kirisamepure.fxwsindustrialblocks.client.lighting.FlashlightPose;
import com.kirisamepure.fxwsindustrialblocks.lighting.FlashlightItem;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
abstract class AvatarRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
	private void fxwsib$findFlashlights(Avatar avatar, AvatarRenderState state, float partial, CallbackInfo info) {
		// Not set at all rather than false, the state is used again for other players.
		state.setData(FlashlightPose.RIGHT, FlashlightItem.isOn(avatar.getItemHeldByArm(HumanoidArm.RIGHT)) ? true : null);
		state.setData(FlashlightPose.LEFT, FlashlightItem.isOn(avatar.getItemHeldByArm(HumanoidArm.LEFT)) ? true : null);
	}
}
