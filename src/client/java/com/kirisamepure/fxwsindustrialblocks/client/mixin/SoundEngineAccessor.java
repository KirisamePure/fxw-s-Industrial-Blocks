package com.kirisamepure.fxwsindustrialblocks.client.mixin;

import java.util.Map;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(SoundEngine.class)
public interface SoundEngineAccessor {
	@Accessor("instanceToChannel")
	Map<SoundInstance, ChannelAccess.ChannelHandle> fxwsib$instanceToChannel();

	/** Includes the volume sliders of the options screen. */
	@Invoker("calculateVolume")
	float fxwsib$calculateVolume(SoundInstance sound);
}
