package com.kirisamepure.fxwsindustrialblocks.client.mixin;

import com.kirisamepure.fxwsindustrialblocks.client.lighting.FlashlightPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin {
	@Shadow
	@Final
	public ModelPart head;
	@Shadow
	@Final
	public ModelPart rightArm;
	@Shadow
	@Final
	public ModelPart leftArm;

	/** After the poses of all other items, but before the swing of the arm is added. */
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/model/HumanoidModel;setupAttackAnimation(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;F)V"))
	private void fxwsib$pointFlashlights(HumanoidRenderState state, CallbackInfo info) {
		if (state.getData(FlashlightPose.RIGHT) != null) {
			FlashlightPose.apply(rightArm, head, state.isCrouching);
		}
		if (state.getData(FlashlightPose.LEFT) != null) {
			FlashlightPose.apply(leftArm, head, state.isCrouching);
		}
	}
}
