package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.lang.reflect.Method;

import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import net.fabricmc.loader.api.FabricLoader;

/** Asks Iris whether a shader pack is on. Reflection, so that Iris is not needed to build or run the mod. */
public final class ShaderPackCompat {
	private static Object api;
	private static Method inUse;

	static {
		if (FabricLoader.getInstance().isModLoaded("iris")) {
			try {
				Class<?> type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
				api = type.getMethod("getInstance").invoke(null);
				inUse = type.getMethod("isShaderPackInUse");
			} catch (ReflectiveOperationException | LinkageError e) {
				IndustrialBlocks.LOGGER.warn("Unsupported version of Iris, lamps have no colour with shader packs", e);
			}
		}
	}

	private ShaderPackCompat() {
	}

	public static boolean active() {
		if (inUse == null) {
			return false;
		}
		try {
			return (boolean) inUse.invoke(api);
		} catch (ReflectiveOperationException e) {
			inUse = null;
			IndustrialBlocks.LOGGER.warn("Unsupported version of Iris, lamps have no colour with shader packs", e);
			return false;
		}
	}
}
