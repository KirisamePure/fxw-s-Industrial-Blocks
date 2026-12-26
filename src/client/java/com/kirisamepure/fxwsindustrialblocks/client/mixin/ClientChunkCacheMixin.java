package com.kirisamepure.fxwsindustrialblocks.client.mixin;

import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampEffects;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientChunkCache.class)
abstract class ClientChunkCacheMixin {
	@Inject(method = "onLightUpdate", at = @At("HEAD"))
	private void fxwsib$lightChanged(LightLayer layer, SectionPos section, CallbackInfo info) {
		LampEffects.INSTANCE.sectionChanged(section.asLong());
	}
}
