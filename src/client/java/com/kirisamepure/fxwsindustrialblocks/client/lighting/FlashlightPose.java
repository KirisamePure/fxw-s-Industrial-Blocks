package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.geom.ModelPart;

/** An arm that points a flashlight where its holder looks. Each arm on its own, the other one may hold anything. */
public final class FlashlightPose {
	public static final RenderStateDataKey<Boolean> LEFT = RenderStateDataKey.create(() -> "fxw-s-Industrial-Blocks: left arm with a flashlight");
	public static final RenderStateDataKey<Boolean> RIGHT = RenderStateDataKey.create(() -> "fxw-s-Industrial-Blocks: right arm with a flashlight");

	/** Minecraft lowers the arms by this much while sneaking. */
	private static final float CROUCHING = 0.4F;

	private FlashlightPose() {
	}

	public static void apply(ModelPart arm, ModelPart head, boolean crouching) {
		arm.xRot = head.xRot - (float) Math.PI / 2 - (crouching ? CROUCHING : 0);
		arm.yRot = head.yRot;
		arm.zRot = 0;
	}
}
