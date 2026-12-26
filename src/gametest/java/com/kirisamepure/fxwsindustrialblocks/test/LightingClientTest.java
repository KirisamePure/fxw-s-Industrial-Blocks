package com.kirisamepure.fxwsindustrialblocks.test;

import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampEffects;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampScreen;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampAngle;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampColor;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampNetworking.UpdateLamp;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampPoleBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightingBlocks;
import com.kirisamepure.fxwsindustrialblocks.lighting.SodiumLampBlock;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;

/** Lamps in a flat world at night (surface at y = -60). */
public final class LightingClientTest implements FabricClientGameTest {
	private static final String MOD = "fxw-s-industrial-blocks:";
	/** Top of a pole of ten blocks. */
	private static final BlockPos LAMP = new BlockPos(0, -50, 0);

	@Override
	public void runTest(ClientGameTestContext context) {
		TestWorldSave save;
		// The world of the previous test may still be closing.
		context.waitTicks(40);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			run(world, "gamemode creative @a", "time set 18000", "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "gamerule randomTickSpeed 0");
			run(world, "tp @a 0.5 -60 12.5 180 0");
			world.getClientWorld().waitForChunksRender();
			sodiumLamp(context, world);
			placedByHand(context, world);
			streetLight(context, world);
			tunnel(context, world);
			heads(context, world);
			highMast(context, world);
			save = world.getWorldSave();
		}
		context.waitTicks(40);
		try (TestSingleplayerContext world = save.open()) {
			world.getClientWorld().waitForChunksRender();
			context.waitTicks(40);
			check(lightBlocks(world) > 0, "the lamps are out after loading the world");
			run(world, "fill -1 -60 -1 1 -44 0 air");
			context.waitTicks(10);
			check(lightBlocks(world) == 0, lightBlocks(world) + " light blocks left behind after loading the world");
		}
	}

	static void run(TestSingleplayerContext world, String... commands) {
		for (String command : commands) {
			world.getServer().runCommand(command);
		}
	}

	static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}

	static BlockState state(TestSingleplayerContext world, BlockPos pos) {
		return world.getServer().computeOnServer(server -> server.overworld().getBlockState(pos));
	}

	static int light(TestSingleplayerContext world, int x, int y, int z) {
		return world.getServer().computeOnServer(server -> server.overworld().getBrightness(LightLayer.BLOCK, new BlockPos(x, y, z)));
	}

	private static int lightBlocks(TestSingleplayerContext world) {
		return world.getServer().computeOnServer(server -> {
			int count = 0;
			for (BlockPos pos : BlockPos.betweenClosed(-45, -60, -45, 45, -35, 45)) {
				if (server.overworld().getBlockState(pos).is(LightingBlocks.LAMP_LIGHT)) {
					count++;
				}
			}
			return count;
		});
	}

	static void shot(ClientGameTestContext context, TestSingleplayerContext world, String name, String camera) {
		run(world, "gamemode spectator @a", "tp @a " + camera);
		context.runOnClient(client -> client.options.hideGui = true);
		context.waitTicks(30);
		world.getClientWorld().waitForChunksRender();
		context.takeScreenshot(name);
		context.runOnClient(client -> client.options.hideGui = false);
		run(world, "gamemode creative @a");
	}

	private static void sodiumLamp(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "fill 0 -60 0 0 -51 0 " + MOD + "lamp_pole", "setblock 0 -50 0 " + MOD + "high_pressure_sodium_lamp[facing=south,angle=45]");
		context.waitTicks(30);
		check(state(world, new BlockPos(0, -60, 0)).getValue(LampPoleBlock.BASE), "the lowest pole needs a foot");
		check(!state(world, new BlockPos(0, -59, 0)).getValue(LampPoleBlock.BASE), "only the lowest pole has a foot");
		check(!state(world, LAMP.below()).getValue(LampPoleBlock.CAP), "the pole is joined to the lamp");
		check(state(world, LAMP).getValue(SodiumLampBlock.CONNECTIONS.get(Direction.DOWN)), "the lamp is joined to the pole");
		check(light(world, 0, -60, 10) >= 13, "ground in the beam has light " + light(world, 0, -60, 10));
		check(light(world, 0, -60, -16) == 0, "ground behind the lamp has light " + light(world, 0, -60, -16));
		context.waitFor(client -> LampEffects.INSTANCE.litFaces() > 100);
		shot(context, world, "sodium-yellow", "14 -56 22 145 5");

		// Straight down, and nothing may stay behind where the light was.
		run(world, "setblock 0 -50 0 " + MOD + "high_pressure_sodium_lamp[facing=south,angle=90,color=white,down=true]");
		context.waitTicks(30);
		check(light(world, 0, -60, 1) >= 13, "ground below the lamp has light " + light(world, 0, -60, 1));
		check(light(world, 0, -60, 24) == 0, "the old light is still there: " + light(world, 0, -60, 24));
		shot(context, world, "sodium-white", "14 -56 22 145 5");

		// A roof under the lamp keeps the light out.
		run(world, "fill -9 -53 1 9 -53 10 stone", "fill -9 -53 -9 9 -53 0 stone");
		context.waitTicks(30);
		check(light(world, 0, -60, 4) < 6, "light goes through the roof: " + light(world, 0, -60, 4));
		run(world, "fill -9 -53 -9 9 -53 -1 air", "fill -9 -53 0 9 -53 10 air");

		run(world, "fill 0 -60 0 0 -50 0 air");
		context.waitTicks(10);
		check(lightBlocks(world) == 0, lightBlocks(world) + " light blocks left behind");
		context.waitFor(client -> LampEffects.INSTANCE.litFaces() == 0);
	}

	/** Four lamps on a cliff, 36 blocks above the beach. */
	private static void highMast(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "fill 60 -60 -30 70 -45 30 stone_bricks", "fill 71 -61 -30 120 -61 30 cobblestone", "fill 68 -44 0 68 -25 0 " + MOD + "lamp_pole",
				"fill 68 -24 0 68 -23 1 " + MOD + "high_pressure_sodium_lamp[facing=east,angle=60,color=white]", "tp @a 100 -50 40");
		context.waitTicks(100);
		check(light(world, 89, -60, 0) >= 12, "ground 36 blocks below has light " + light(world, 89, -60, 0));
		check(light(world, 97, -60, 6) >= 10, "edge of the light 36 blocks below: " + light(world, 97, -60, 6));
		shot(context, world, "high-mast", "56 -18 42 -145 16");
		run(world, "fill 60 -60 -30 70 -23 30 air");
		context.waitTicks(10);
	}

	/** A row built by hand against a pole, and the settings screen. */
	private static void placedByHand(ClientGameTestContext context, TestSingleplayerContext world) {
		BlockPos lamp = new BlockPos(0, -58, 0);
		run(world, "fill 0 -60 0 0 -59 0 " + MOD + "lamp_pole", "tp @a 0.5 -59 2.5 180 40", "fill 0 -60 1 3 -60 2 stone",
				"item replace entity @a weapon.mainhand with " + MOD + "high_pressure_sodium_lamp");
		context.waitTicks(5);
		run(world, "execute as @a at @s anchored eyes run tp @s ~ ~ ~ facing 0.5 -58 0.5");
		context.waitTicks(3);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(5);
		check(state(world, lamp).is(LightingBlocks.SODIUM_LAMP), "lamp not placed on the pole: " + state(world, lamp));
		check(state(world, lamp).getValue(LampBlock.FACING) == Direction.SOUTH, "lamp should face the player");

		run(world, "clear @a", "execute as @a at @s anchored eyes run tp @s ~ ~ ~ facing 0.5 -57.5 0.5");
		context.waitTicks(3);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(LampScreen.class);
		context.clickScreenButton("screen.fxw-s-industrial-blocks.lamp.color.white");
		context.clickScreenButton("60°");
		context.waitTicks(5);
		check(state(world, lamp).getValue(LampBlock.COLOR) == LampColor.WHITE, "colour did not reach the server");
		check(state(world, lamp).getValue(SodiumLampBlock.ANGLE) == LampAngle.DEG_60, "angle did not reach the server");
		context.takeScreenshot("lamp-screen");
		context.clickScreenButton("gui.done");
		context.waitForScreen(null);

		// Clicking the side of a lamp with another lamp continues the row with the same settings.
		run(world, "item replace entity @a weapon.mainhand with " + MOD + "high_pressure_sodium_lamp",
				"tp @a 2.6 -59 1.6", "execute as @a at @s anchored eyes run tp @s ~ ~ ~ facing 0.68 -57.5 0.45");
		context.waitTicks(3);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(5);
		BlockState next = state(world, lamp.east());
		check(next.is(LightingBlocks.SODIUM_LAMP), "no second lamp: " + next);
		check(next.getValue(LampBlock.COLOR) == LampColor.WHITE && next.getValue(SodiumLampBlock.ANGLE) == LampAngle.DEG_60
				&& next.getValue(LampBlock.FACING) == Direction.SOUTH, "second lamp has other settings: " + next);
		check(next.getValue(SodiumLampBlock.CONNECTIONS.get(Direction.WEST)) && state(world, lamp).getValue(SodiumLampBlock.CONNECTIONS.get(Direction.EAST)), "lamps are not joined");

		// Survival: no screen, and a forged packet changes nothing.
		run(world, "clear @a", "gamemode survival @a");
		context.waitTicks(5);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(5);
		check(context.computeOnClient(client -> client.screen == null), "the screen opened in survival mode");
		context.runOnClient(client -> ClientPlayNetworking.send(new UpdateLamp(lamp, LightingBlocks.SODIUM_LAMP.defaultBlockState())));
		context.waitTicks(5);
		check(state(world, lamp).getValue(LampBlock.COLOR) == LampColor.WHITE, "the server accepted settings from a survival player");
		run(world, "gamemode creative @a", "fill -2 -60 -2 3 -57 2 air");
	}

	/** Like a road along a low wall. */
	private static void streetLight(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "fill -4 -61 -30 0 -61 12 gray_concrete", "fill 1 -60 -30 1 -60 12 smooth_stone");
		for (int z = -28; z <= 8; z += 6) {
			run(world, "setblock 0 -60 " + z + " " + MOD + "street_light[facing=west]");
		}
		context.waitTicks(40);
		check(light(world, -1, -60, 8) >= 12, "road in front of the street light has light " + light(world, -1, -60, 8));
		shot(context, world, "street-lights", "-1.2 -59.6 13.5 180 10");
		run(world, "tp @a -1.5 -60 8.5", "execute as @a at @s anchored eyes run tp @s ~ ~ ~ facing 0.9 -59.2 8.5");
		context.waitTicks(3);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(LampScreen.class);
		check(!context.tryClickScreenButton("60°"), "a street light has no angle");
		context.clickScreenButton("screen.fxw-s-industrial-blocks.lamp.color.white");
		context.waitTicks(20);
		context.takeScreenshot("street-light-screen");
		context.clickScreenButton("gui.done");
		context.waitForScreen(null);
		check(state(world, new BlockPos(0, -60, 8)).getValue(LampBlock.COLOR) == LampColor.WHITE, "street light colour did not reach the server");

		run(world, "setblock 1 -60 8 air");
		context.waitTicks(3);
		check(state(world, new BlockPos(0, -60, 8)).isAir(), "a street light needs its wall");
		run(world, "fill 0 -60 -30 1 -60 12 air");
		context.waitTicks(5);
		check(lightBlocks(world) == 0, lightBlocks(world) + " light blocks left behind by street lights");
	}

	private static void tunnel(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "fill -6 -61 -40 6 -53 10 stone", "fill -5 -60 -40 5 -54 10 air", "fill -5 -61 -40 5 -61 10 light_gray_concrete",
				"fill -2 -54 -40 -2 -54 10 " + MOD + "high_pressure_sodium_lamp[facing=south,angle=90,color=white]",
				"fill 2 -54 -40 2 -54 10 " + MOD + "lamp_pole");
		for (int z = -38; z <= 10; z += 6) {
			run(world, "fill -2 -54 " + (z + 1) + " -2 -54 " + (z + 5) + " air");
		}
		run(world, "fill 2 -54 -40 2 -54 10 air");
		context.waitTicks(60);
		shot(context, world, "tunnel", "1 -58.5 10 172 2");
		run(world, "fill -6 -61 -40 6 -53 10 air", "fill -6 -61 -40 6 -61 10 grass_block");
		context.waitTicks(5);
	}

	/** Close look at every angle, the joined backs and a mast with a cluster of lamps, by day. */
	private static void heads(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "time set noon");
		int x = -6;
		for (LampAngle angle : LampAngle.values()) {
			run(world, "setblock " + x + " -58 0 " + MOD + "high_pressure_sodium_lamp[facing=south,angle=" + angle.getSerializedName() + ",color=" + (x % 4 == 0 ? "white" : "yellow") + "]");
			x += 2;
		}
		run(world, "fill -5 -60 0 -5 -58 0 " + MOD + "lamp_pole", "fill 5 -60 0 5 -58 0 " + MOD + "lamp_pole",
				"fill -3 -58 0 3 -58 0 " + MOD + "high_pressure_sodium_lamp[facing=south,angle=45] replace air");
		context.waitTicks(20);
		shot(context, world, "heads-front", "1.5 -58.6 5.5 165 2");
		shot(context, world, "heads-back", "3.5 -57.5 -4 25 18");
		run(world, "fill -7 -60 0 7 -57 0 air", "time set 18000", "fill 0 -60 0 0 -45 0 " + MOD + "lamp_pole", "setblock 0 -44 0 " + MOD + "high_pressure_sodium_lamp[facing=south,angle=60]",
				"setblock 1 -45 0 " + MOD + "high_pressure_sodium_lamp[facing=east,angle=60]", "setblock -1 -45 0 " + MOD + "high_pressure_sodium_lamp[facing=west,angle=60]",
				"setblock 0 -45 -1 " + MOD + "high_pressure_sodium_lamp[facing=north,angle=60]", "fill 6 -60 6 9 -57 9 bricks", "fill -10 -60 8 -5 -58 9 stone_brick_stairs");
		context.waitTicks(60);
		shot(context, world, "mast", "22 -52 26 140 8");
	}
}
