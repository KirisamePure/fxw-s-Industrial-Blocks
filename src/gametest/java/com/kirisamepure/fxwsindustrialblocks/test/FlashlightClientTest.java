package com.kirisamepure.fxwsindustrialblocks.test;

import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.check;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.run;

import com.kirisamepure.fxwsindustrialblocks.client.lighting.Flashlights;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampEffects;
import com.kirisamepure.fxwsindustrialblocks.lighting.FlashlightItem;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

/** Flashlights in a dark tunnel and outside at night. */
public final class FlashlightClientTest implements FabricClientGameTest {
	private static final String MOD = "fxw-s-industrial-blocks:";

	@Override
	public void runTest(ClientGameTestContext context) {
		// The world of the previous test may still be closing.
		context.waitTicks(40);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			run(world, "gamemode survival @a", "time set 18000", "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "gamerule randomTickSpeed 0", "gamerule sendCommandFeedback false");
			world.getClientWorld().waitForChunksRender();
			// A tunnel with stairs, plants, a chest and a sheep
			run(world, "fill -5 -61 -30 5 -54 8 stone", "fill -4 -60 -29 4 -55 7 air", "fill -4 -61 -29 4 -61 7 grass_block", "fill -5 -60 -14 -3 -55 -14 bricks", "setblock 2 -60 -6 oak_stairs", "setblock 3 -60 -6 oak_planks",
					"setblock -2 -60 -5 short_grass", "setblock -3 -60 -7 poppy", "setblock 0 -60 -9 chest[facing=south]", "summon sheep 1.5 -60 -9.5 {NoAI:1b,Rotation:[0f,0f]}", "fill 1 -60 -20 4 -57 -20 glass");
			run(world, "tp @a 0.5 -60 1.5 180 6");
			toggling(context, world);
			tunnel(context, world);
			covered(context, world);
			held(context, world);
			outside(context, world);
		}
	}

	private static boolean isOn(ClientGameTestContext context, TestSingleplayerContext world, InteractionHand hand) {
		boolean client = context.computeOnClient(minecraft -> FlashlightItem.isOn(minecraft.player.getItemInHand(hand)));
		check(client == world.getServer().computeOnServer(server -> FlashlightItem.isOn(server.getPlayerList().getPlayers().getFirst().getItemInHand(hand))), "client and server disagree on the " + hand);
		return client;
	}

	private static void toggling(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "item replace entity @a weapon.mainhand with " + MOD + "flashlight");
		context.waitTicks(20);
		context.takeScreenshot("flashlight-off");
		check(!isOn(context, world, InteractionHand.MAIN_HAND) && count(context) == 0, "a new flashlight is on");
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(5);
		check(isOn(context, world, InteractionHand.MAIN_HAND) && count(context) == 1, "not switched on");
		// Holding the key down is one press.
		context.getInput().holdKeyFor(options -> options.keyUse, 30);
		context.waitTicks(5);
		check(!isOn(context, world, InteractionHand.MAIN_HAND) && count(context) == 0, "not switched off by a long press");
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(5);
		// Into the other hand and back, and through the inventory
		context.getInput().pressKey(options -> options.keySwapOffhand);
		context.waitTicks(5);
		check(isOn(context, world, InteractionHand.OFF_HAND) && count(context) == 1, "off after a change of hands");
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(5);
		check(!isOn(context, world, InteractionHand.OFF_HAND), "cannot be switched in the other hand");
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(5);
		run(world, "item replace entity @a container.12 from entity @p weapon.offhand", "item replace entity @a weapon.offhand with air", "item replace entity @a hotbar.4 with " + MOD + "flashlight",
				"item replace entity @a hotbar.5 with " + MOD + "strong_flashlight", "item replace entity @a hotbar.6 with " + MOD + "strong_flashlight[" + MOD + "switched_on={}]");
		context.waitTicks(5);
		check(count(context) == 0, "shines out of the inventory");
		context.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
		context.waitTicks(5);
		context.takeScreenshot("flashlight-inventory");
		context.setScreen(() -> null);
		run(world, "item replace entity @a weapon.mainhand from entity @p container.12");
		context.waitTicks(5);
		check(isOn(context, world, InteractionHand.MAIN_HAND) && count(context) == 1, "off after it was in the inventory");
	}

	private static int count(ClientGameTestContext context) {
		return context.computeOnClient(client -> Flashlights.INSTANCE.count());
	}

	private static void ready(ClientGameTestContext context) {
		context.waitTicks(10);
		context.waitFor(client -> Flashlights.INSTANCE.surfaces() > 0 && !Flashlights.INSTANCE.isBusy());
		context.waitTicks(10);
	}

	private static void tunnel(ClientGameTestContext context, TestSingleplayerContext world) {
		ready(context);
		context.takeScreenshot("flashlight-tunnel");
		int surfaces = context.computeOnClient(client -> Flashlights.INSTANCE.surfaces());
		// Things that are not blocks are lit as well, but only in the light.
		check(context.computeOnClient(client -> LightTexture.block(Flashlights.INSTANCE.light(0, new Vec3(0.5, -59.5, -9)))) > 9, "a chest in the light stays dark");
		check(context.computeOnClient(client -> LightTexture.block(Flashlights.INSTANCE.light(0, new Vec3(0.5, -59.5, 5)))) == 0, "light behind the holder");
		run(world, "fill -2 -60 -4 1 -59 -4 gold_block");
		ready(context);
		check(context.computeOnClient(client -> Flashlights.INSTANCE.surfaces()) > surfaces, "a new block is not lit");
		context.takeScreenshot("flashlight-block");
		run(world, "fill -2 -60 -4 1 -59 -4 air", "tp @a -2.5 -60 -3 180 40");
		ready(context);
		context.takeScreenshot("flashlight-close");
		run(world, "tp @a 0.5 -60 1.5 180 6", "item replace entity @a weapon.mainhand with " + MOD + "strong_flashlight[" + MOD + "switched_on={}]");
		ready(context);
		context.takeScreenshot("flashlight-strong-tunnel");
	}

	/** Parts of a block that another one hides are not lit: they would show as bright lines along its edges. */
	private static void covered(ClientGameTestContext context, TestSingleplayerContext world) {
		String[] blocks = {"air", "glass", "oak_fence", "stone_slab", "stone_slab[type=double]", "stone_stairs[facing=east]", "stone_stairs[facing=west]", "stone_stairs[facing=north]"};
		// The fence reaches the block with two thin rails.
		double[] lit = {1, 1, 1 - 12 / 256.0, 0.5, 0, 0, 0.5, 0.25};
		for (int i = 0; i < blocks.length; i++) {
			run(world, "setblock -1 -57 -4 stone", "setblock -2 -57 -4 " + blocks[i]);
			context.waitTicks(3);
			double area = context.computeOnClient(client -> Flashlights.litArea(client.level, new BlockPos(-1, -57, -4), Direction.WEST));
			check(Math.abs(area - lit[i]) < 0.001, area + " of a side is lit next to " + blocks[i]);
		}
		run(world, "setblock -1 -57 -4 air", "setblock -2 -57 -4 air");
	}

	/** Seen from outside: the arm points the light, and the light casts shadows. */
	private static void held(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "item replace entity @a weapon.mainhand with " + MOD + "flashlight[" + MOD + "switched_on={}]", "fill -1 -60 -6 -1 -58 -6 oak_fence", "tp @a 0.5 -60 -1.5 180 10");
		context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		ready(context);
		context.takeScreenshot("flashlight-behind");
		run(world, "tp @a 0.5 -60 -5.5 0 0");
		context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
		ready(context);
		context.takeScreenshot("flashlight-front");
		run(world, "item replace entity @a weapon.mainhand with " + MOD + "strong_flashlight[" + MOD + "switched_on={}]", "tp @a 0.5 -60 -5.5 150 25");
		ready(context);
		context.takeScreenshot("flashlight-side");
		context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
	}

	private static void outside(ClientGameTestContext context, TestSingleplayerContext world) {
		int before = context.computeOnClient(client -> client.options.renderDistance().get());
		context.runOnClient(client -> {
			client.options.renderDistance().set(12);
			client.options.broadcastOptions();
		});
		run(world, "fill 41 -57 9 43 -57 11 stone", "tp @a 42 -56 10 200 4");
		// The framework's wait for all chunks never ends at a changed distance.
		context.waitFor(client -> client.level.getChunkSource().hasChunk(3, -9) && client.level.getChunkSource().hasChunk(6, -9), 1200);
		for (int i = 1; i <= 6; i++) {
			run(world, "fill " + (30 + i * 10) + " -60 " + (-i * 22) + " " + (36 + i * 10) + " " + (-56 + i * 2) + " " + (-i * 22 - 2) + " " + (i % 2 == 0 ? "bricks" : "oak_planks"));
		}
		run(world, "place feature oak 46 -60 -20", "place feature oak 58 -60 -60", "item replace entity @a weapon.mainhand with " + MOD + "flashlight[" + MOD + "switched_on={}]");
		context.waitTicks(60);
		ready(context);
		context.takeScreenshot("flashlight-outside");
		run(world, "item replace entity @a weapon.mainhand with " + MOD + "strong_flashlight");
		context.waitTicks(20);
		context.takeScreenshot("flashlight-outside-dark");
		context.getInput().pressKey(options -> options.keyUse);
		ready(context);
		context.computeOnClient(client -> LampEffects.INSTANCE.frameTime());
		context.waitTicks(40);
		System.out.println("Strong flashlight: " + context.computeOnClient(client -> LampEffects.INSTANCE.frameTime()) + " ns each frame, " + context.computeOnClient(client -> Flashlights.INSTANCE.surfaces()) + " surfaces");
		context.takeScreenshot("flashlight-outside-strong");
		run(world, "time set noon");
		context.waitTicks(20);
		context.takeScreenshot("flashlight-day");
		context.runOnClient(client -> {
			client.options.renderDistance().set(before);
			client.options.broadcastOptions();
		});
	}
}
