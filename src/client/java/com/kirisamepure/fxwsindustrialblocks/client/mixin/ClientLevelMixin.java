package com.kirisamepure.fxwsindustrialblocks.client.mixin;

import com.kirisamepure.fxwsindustrialblocks.client.lighting.Flashlights;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampEffects;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.MovingLights;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
abstract class ClientLevelMixin {
	@Inject(method = "sendBlockUpdated", at = @At("HEAD"))
	private void fxwsib$blockChanged(BlockPos pos, BlockState before, BlockState after, int flags, CallbackInfo info) {
		LampEffects.INSTANCE.sectionChanged(SectionPos.asLong(pos));
		MovingLights.INSTANCE.blockChanged(pos, before, after);
		Flashlights.INSTANCE.blockChanged(pos, before, after);
	}
}
