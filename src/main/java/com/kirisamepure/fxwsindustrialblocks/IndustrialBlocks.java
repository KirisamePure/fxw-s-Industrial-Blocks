package com.kirisamepure.fxwsindustrialblocks;

import com.kirisamepure.fxwsindustrialblocks.lighting.LightingBlocks;
import com.kirisamepure.fxwsindustrialblocks.misc.MiscBlocks;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class IndustrialBlocks implements ModInitializer {
	public static final String MOD_ID = "fxw-s-industrial-blocks";
	public static final Logger LOGGER = LoggerFactory.getLogger("fxw-s-Industrial-Blocks");

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		SoundBlocks.register();
		SoundBlockNetworking.register();
		LightingBlocks.register();
		MiscBlocks.register();
	}
}
