package com.kirisamepure.fxwsindustrialblocks.test;

import static com.kirisamepure.fxwsindustrialblocks.test.LedTubeClientTest.slide;
import static com.kirisamepure.fxwsindustrialblocks.test.LedTubeClientTest.use;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.check;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.light;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.run;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.state;

import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampScreen;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LighthouseEffects;
import com.kirisamepure.fxwsindustrialblocks.lighting.LighthouseBlock;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.CloudStatus;
import net.minecraft.core.BlockPos;

/** The lighthouse lamp between two walls, 200 and 60 blocks away. */
public final class LighthouseClientTest implements FabricClientGameTest {
	private static final String MOD = "fxw-s-industrial-blocks:";

	@Override
	public void runTest(ClientGameTestContext context) {
		// The world of the previous test may still be closing.
		context.waitTicks(40);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			run(world, "gamemode creative @a", "time set 18000", "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "tp @a 0.5 -60 12.5 180 0");
			world.getClientWorld().waitForChunksRender();
			lighthouse(context, world);
		}
		context.waitTicks(40);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			run(world, "gamemode creative @a", "time set 18000", "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "tp @a 0.5 -60 12.5 180 0");
			world.getClientWorld().waitForChunksRender();
			glass(context, world);
		}
		context.waitTicks(40);
		TestWorldSave save;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			run(world, "gamemode creative @a", "time set 18000", "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "tp @a 0.5 -60 12.5 180 0");
			island(context, world);
			save = world.getWorldSave();
		}
		context.waitTicks(40);
		try (TestSingleplayerContext world = save.open()) {
			context.waitFor(client -> LighthouseEffects.INSTANCE.litFaces() > 60, 200);
			check(!lampLoaded(world), "the lamp should not be loaded");
			// Removed far away: the beams go out here too
			run(world, "forceload add 0 -300", "setblock 0 -40 -300 air");
			context.waitFor(client -> LighthouseEffects.INSTANCE.litFaces() == 0, 200);
		}
	}

	private static void view(ClientGameTestContext context, TestSingleplayerContext world, String name, String camera) {
		run(world, "gamemode spectator @a", "tp @a " + camera);
		context.runOnClient(client -> client.options.hideGui = true);
		context.waitTicks(60);
		context.takeScreenshot(name);
		context.runOnClient(client -> client.options.hideGui = false);
		run(world, "gamemode creative @a");
	}

	private static void lighthouse(ClientGameTestContext context, TestSingleplayerContext world) {
		int before = context.computeOnClient(client -> client.options.renderDistance().get());
		context.runOnClient(client -> {
			client.options.renderDistance().set(14);
			client.options.broadcastOptions();
		});
		run(world, "tp @a 0.5 -40 0.5");
		// The framework's wait for all chunks never ends at a changed distance, so wait for the chunk of the far wall.
		context.waitFor(client -> client.level.getChunkSource().hasChunk(0, -13) && client.level.getChunkSource().hasChunk(0, 4), 1200);
		// Walls 200 blocks to the north and 60 blocks to the south
		run(world, "fill -40 -60 -200 40 -36 -200 bricks", "fill -40 -60 60 40 -36 60 stone_bricks", "fill 0 -60 0 0 -51 0 stone_bricks",
				"setblock 0 -50 0 " + MOD + "lighthouse_lamp[facing=north,speed=0]");
		context.waitTicks(60);
		int faces = context.computeOnClient(client -> LighthouseEffects.INSTANCE.litFaces());
		check(faces > 60, "the lighthouse lights only " + faces + " faces");
		check(light(world, 0, -50, 0) == 15, "lighthouse has light " + light(world, 0, -50, 0));
		view(context, world, "lighthouse-far", "9 -48 14 172 4");
		view(context, world, "lighthouse-wall", "12 -50 -165 160 -2");
		view(context, world, "lighthouse-near-wall", "10 -50 35 22 0");
		view(context, world, "lighthouse-into", "0.5 -50.6 -60 0 -1");
		run(world, "time set noon");
		view(context, world, "lighthouse-close", "1.9 -48.9 -1.6 45 30");
		view(context, world, "lighthouse-day", "9 -48 14 172 4");
		run(world, "time set 18000", "tp @a 0.5 -51 3.2", "fill -1 -52 2 1 -52 4 stone");
		context.waitTicks(3);

		run(world, "clear @a");
		use(context, world, "0.5 -51 3.2", "0.5 -49.5 0.5");
		context.waitForScreen(LampScreen.class);
		slide(context, 0.5);
		context.takeScreenshot("lighthouse-screen");
		check(state(world, new BlockPos(0, -50, 0)).getValue(LighthouseBlock.SPEED) == 10, "speed: " + state(world, new BlockPos(0, -50, 0)));
		// 10 turns per minute: a quarter in 30 ticks, the walls are dark in between
		context.waitFor(client -> LighthouseEffects.INSTANCE.litFaces() < 20, 200);
		context.waitFor(client -> LighthouseEffects.INSTANCE.litFaces() > 60, 200);
		context.clickScreenButton("options.off");
		context.waitTicks(5);
		check(!state(world, new BlockPos(0, -50, 0)).getValue(LighthouseBlock.ON), "the lighthouse is still on");
		context.waitTicks(20);
		for (int x = 0; x <= 32; x += 4) {
			// Minecraft works light out on another thread, which can take a while on a busy computer.
			for (int i = 0; i < 180 && (light(world, x, -60, 5) > 0 || light(world, x, -50, 0) > 0); i++) {
				context.waitTick();
			}
			check(light(world, x, -60, 5) == 0 && light(world, x, -50, 0) == 0, "light left behind at " + x);
		}
		check(context.computeOnClient(client -> LighthouseEffects.INSTANCE.litFaces()) == 0, "the beams are still there");
		context.clickScreenButton("gui.done");
		context.waitForScreen(null);
		run(world, "setblock 0 -50 0 " + MOD + "lighthouse_lamp[facing=north,speed=6]");
		view(context, world, "lighthouse-turning", "60 -44 70 140 4");
		context.runOnClient(client -> {
			client.options.renderDistance().set(before);
			client.options.broadcastOptions();
		});
	}

	/** Beams shine through glass onto the wall behind it, and are seen through it. */
	private static void glass(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "fill -12 -60 -40 12 -40 -40 bricks", "setblock 0 -50 0 " + MOD + "lighthouse_lamp[facing=north,speed=0]",
				"fill 6 -60 10 6 -50 10 " + MOD + "lamp_pole", "setblock 6 -49 10 " + MOD + "high_pressure_sodium_lamp[facing=north,angle=45,color=white]");
		context.waitTicks(40);
		int open = context.computeOnClient(client -> LighthouseEffects.INSTANCE.litFaces());
		check(open > 20, "wall in the open: " + open);
		for (String clear : new String[] {"glass", "glass_pane", "red_stained_glass", "red_stained_glass_pane", "ice", "slime_block"}) {
			run(world, "fill -12 -58 -20 12 -42 -20 " + clear);
			context.waitTicks(20);
			int faces = context.computeOnClient(client -> LighthouseEffects.INSTANCE.litFaces());
			check(faces == open, clear + " lets through " + faces + " of " + open);
		}
		run(world, "fill -12 -58 -20 12 -42 -20 tinted_glass");
		context.waitTicks(20);
		// The spot is smaller here than on the wall, which lies twice as far away.
		int tinted = context.computeOnClient(client -> LighthouseEffects.INSTANCE.litFaces());
		check(tinted > 0 && tinted < open, "tinted glass lets light through: " + tinted + " of " + open);
		view(context, world, "glass-tinted", "14 -50 -4 150 2");
		run(world, "fill -12 -58 -20 12 -42 -20 light_blue_stained_glass");
		view(context, world, "glass-wall", "14 -50 -4 150 2");
		// Looking through windows of all kinds at beams, with clouds behind them
		context.runOnClient(client -> client.options.cloudStatus().set(CloudStatus.FANCY));
		run(world, "fill 20 -58 -14 20 -42 -9 red_stained_glass", "fill 20 -58 -8 20 -42 -3 ice", "fill 20 -58 -2 20 -42 3 glass", "fill 20 -58 4 20 -42 9 lime_stained_glass_pane", "fill 20 -58 10 20 -42 14 slime_block");
		context.waitTicks(20);
		view(context, world, "glass-windows", "36 -56 0 90 -8");
		view(context, world, "lamp-clouds", "14 -59 22 140 -32");
		context.runOnClient(client -> client.options.cloudStatus().set(CloudStatus.OFF));
	}

	private static boolean lampLoaded(TestSingleplayerContext world) {
		return world.getServer().computeOnServer(server -> server.overworld().isLoaded(new BlockPos(0, -40, -300)));
	}

	/** A lamp 300 blocks away, in a chunk that nobody has loaded, and walls near the player. */
	private static void island(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "forceload add -48 -348 48 -252");
		context.waitTicks(60);
		run(world, "fill -4 -60 -304 4 -41 -296 stone_bricks", "fill 9 -60 -320 24 -60 -280 water", "setblock 0 -40 -300 " + MOD + "lighthouse_lamp[facing=south,speed=0,tilt=3]",
				"fill -20 -60 -4 -6 -50 -4 bricks", "fill -5 -60 -20 6 -48 -20 white_concrete", "fill 7 -60 -2 16 -54 -2 oak_planks");
		// Until the water has stopped flowing
		context.waitTicks(100);
		check(light(world, 0, -60, -290) >= 8 && light(world, 28, -59, -300) >= 8 && light(world, 20, -59, -300) >= 8,
				"light around the lighthouse: " + light(world, 0, -60, -290) + " " + light(world, 28, -59, -300) + " on water " + light(world, 20, -59, -300));
		run(world, "forceload remove all");
		for (int i = 0; i < 30 && lampLoaded(world); i++) {
			context.waitTicks(20);
		}
		check(!lampLoaded(world), "the lamp is still loaded");
		check(context.computeOnClient(client -> !client.level.isLoaded(new BlockPos(0, -40, -100))), "the chunks in between should be missing");
		int faces = context.computeOnClient(client -> LighthouseEffects.INSTANCE.litFaces());
		check(faces > 60, "the distant lighthouse lights only " + faces + " faces");
		view(context, world, "island-walls", "12 -54 -52 12 0");
		view(context, world, "island-high", "30 -40 30 150 8");
		run(world, "forceload add 0 -300", "setblock 0 -40 -300 " + MOD + "lighthouse_lamp[facing=south,speed=1,tilt=3]");
		context.waitTicks(20);
		run(world, "forceload remove all");
		view(context, world, "island-turning-1", "12 -54 40 175 -4");
		context.waitTicks(100);
		view(context, world, "island-turning-2", "30 -45 30 165 0");
		// Clouds and rain must not cover the beam
		context.runOnClient(client -> client.options.cloudStatus().set(CloudStatus.FANCY));
		run(world, "weather rain");
		context.waitTicks(100);
		view(context, world, "island-rain", "40 -58 40 170 -8");
		view(context, world, "island-clouds", "40 -58 -170 163 -8");
		run(world, "weather clear");
		context.runOnClient(client -> client.options.cloudStatus().set(CloudStatus.OFF));
		run(world, "forceload add -48 -348 48 -252");
		context.waitTicks(20);
		run(world, "setblock 0 -40 -300 " + MOD + "lighthouse_lamp[facing=south,speed=0,tilt=3]", "tp @a 30 -35 -260");
		context.waitTicks(100);
		view(context, world, "island-lamp", "45 -30 -262 128 18");
		run(world, "forceload remove all", "tp @a 0.5 -60 12.5 180 0");
		context.waitTicks(100);
	}
}
