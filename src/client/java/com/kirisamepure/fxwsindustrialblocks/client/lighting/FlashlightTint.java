package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import com.mojang.serialization.MapCodec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import org.jetbrains.annotations.Nullable;

/**
 * How bright the metal of a flashlight that is on looks. Its model is drawn in full light, because Minecraft's dim light
 * is so yellow that silver would look like bronze. This makes it darker again, but keeps it grey.
 */
public record FlashlightTint() implements ItemTintSource {
	public static final MapCodec<FlashlightTint> CODEC = MapCodec.unit(new FlashlightTint());
	/** In complete darkness: some of its own light falls on it. */
	private static final float LEAST = 0.55F;

	@Override
	public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity holder) {
		if (level == null || holder == null) {
			return -1;
		}
		BlockPos eyes = BlockPos.containing(holder.getEyePosition());
		float block = level.getBrightness(LightLayer.BLOCK, eyes) / 15.0F;
		float sky = level.getBrightness(LightLayer.SKY, eyes) / 15.0F * (0.25F + 0.75F * LampEffects.daylight(Minecraft.getInstance()));
		float most = Math.max(block, sky);
		// Like the brightness of light levels in Minecraft
		int grey = Math.round(255 * Mth.lerp(most / (4 - 3 * most), LEAST, 1));
		return ARGB.color(grey, grey, grey);
	}

	@Override
	public MapCodec<FlashlightTint> type() {
		return CODEC;
	}
}
