package com.kirisamepure.fxwsindustrialblocks.lighting;

import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Unit;
import net.minecraft.world.item.Item;

/** Lights that are not blocks. */
public final class LightingItems {
	/** Only there while it is on. */
	public static final DataComponentType<Unit> SWITCHED_ON = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, IndustrialBlocks.id("switched_on"),
			DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(Unit.STREAM_CODEC).build());
	public static final FlashlightItem FLASHLIGHT = register("flashlight", 40, 25);
	public static final FlashlightItem STRONG_FLASHLIGHT = register("strong_flashlight", 192, 42);

	private LightingItems() {
	}

	static void register() {
	}

	private static FlashlightItem register(String name, int range, double halfAngle) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, IndustrialBlocks.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, new FlashlightItem(new Item.Properties().setId(key).stacksTo(1), range, halfAngle));
	}
}
