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
		check(!state(world, new BlockPos(0, -50, 0)).getValue(LighthouseBlock.ON) && light(world, 0, -50, 0) == 0, "the lighthouse is still on");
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
}
