package com.kirisamepure.fxwsindustrialblocks.client.mixin;

import com.mojang.blaze3d.audio.Channel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Channel.class)
public interface ChannelAccessor {
	/** The OpenAL source. */
	@Accessor("source")
	int fxwsib$source();
}
