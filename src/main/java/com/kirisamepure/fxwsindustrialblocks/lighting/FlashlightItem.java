package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** A light in the hand. Whether it is on belongs to the stack, so it stays that way wherever the stack goes. */
public final class FlashlightItem extends Item {
	private final int range;
	private final double halfAngle;

	/** @param halfAngle of the cone of light, in degrees */
	public FlashlightItem(Properties properties, int range, double halfAngle) {
		super(properties);
		this.range = range;
		this.halfAngle = Math.toRadians(halfAngle);
	}

	public int range() {
		return range;
	}

	public double halfAngle() {
		return halfAngle;
	}

	public static boolean isOn(ItemStack stack) {
		return stack.getItem() instanceof FlashlightItem && stack.has(LightingItems.SWITCHED_ON);
	}

	/** The hand with the light that is on, the stronger one if both are. */
	@Nullable
	public static InteractionHand lit(LivingEntity holder) {
		boolean main = isOn(holder.getMainHandItem());
		boolean off = isOn(holder.getOffhandItem());
		if (main && off) {
			off = ((FlashlightItem) holder.getOffhandItem().getItem()).range > ((FlashlightItem) holder.getMainHandItem().getItem()).range;
			main = !off;
		}
		return main ? InteractionHand.MAIN_HAND : off ? InteractionHand.OFF_HAND : null;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		boolean on = !isOn(stack);
		if (on) {
			stack.set(LightingItems.SWITCHED_ON, Unit.INSTANCE);
		} else {
			stack.remove(LightingItems.SWITCHED_ON);
		}
		level.playSound(player, player.getX(), player.getEyeY(), player.getZ(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.25F, on ? 1.9F : 1.6F);
		// Without a swing: the hand keeps pointing the light.
		return InteractionResult.CONSUME;
	}

	@Override
	public boolean allowComponentsUpdateAnimation(Player player, InteractionHand hand, ItemStack before, ItemStack after) {
		return false;
	}
}
