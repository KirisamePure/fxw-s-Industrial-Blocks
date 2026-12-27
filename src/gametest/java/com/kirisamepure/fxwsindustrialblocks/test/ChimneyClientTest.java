package com.kirisamepure.fxwsindustrialblocks.test;

import static com.kirisamepure.fxwsindustrialblocks.test.LedTubeClientTest.slide;
import static com.kirisamepure.fxwsindustrialblocks.test.LedTubeClientTest.use;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.check;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.light;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.run;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.shot;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.state;

import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampEffects;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampScreen;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.MovingLights;
import com.kirisamepure.fxwsindustrialblocks.lighting.ExhaustVentBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightingBlocks;
import com.kirisamepure.fxwsindustrialblocks.lighting.SearchlightBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.SearchSweep;
import com.kirisamepure.fxwsindustrialblocks.lighting.SmokeKind;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;

/** Chimneys with their lights, vents and a searchlight in the open. */
public final class ChimneyClientTest implements FabricClientGameTest {
	private static final String MOD = "fxw-s-industrial-blocks:";

	@Override
	public void runTest(ClientGameTestContext context) {
		// The world of the previous test may still be closing.
		context.waitTicks(40);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			run(world, "gamemode creative @a", "time set 18000", "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "gamerule randomTickSpeed 0", "tp @a 0.5 -60 5.5 180 0");
			world.getClientWorld().waitForChunksRender();
			outside(context, world);
		}
	}

	private static void outside(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "fill -30 -61 -40 30 -61 20 andesite", "fill -24 -60 -36 24 -50 -34 stone_bricks",
				"fill 10 -60 -26 13 -36 -23 bricks", "setblock 11 -35 -24 " + MOD + "exhaust_vent[size=large,kind=smoke,density=4]", "setblock 13 -35 -23 " + MOD + "obstruction_light", "setblock 10 -35 -26 " + MOD + "obstruction_light[flash=false]",
				"fill -14 -60 -24 -14 -52 -24 " + MOD + "lamp_pole", "setblock -14 -51 -24 " + MOD + "obstruction_light",
				"setblock -6 -60 -20 " + MOD + "exhaust_vent[size=medium,density=4]",
				"setblock -10 -60 -20 " + MOD + "exhaust_vent[size=medium,density=4,kind=smoke]");
		BlockPos lamp = new BlockPos(6, -60, 0);
		run(world, "item replace entity @a weapon.mainhand with " + MOD + "searchlight");
		use(context, world, "6.5 -60 3.5 180 0", "6.5 -60 0.5");
		context.waitTicks(5);
		check(state(world, lamp).is(LightingBlocks.SEARCHLIGHT) && state(world, lamp).getValue(SearchlightBlock.ROTATION) == 8, "searchlight does not shine where the player looks: " + state(world, lamp));
		run(world, "clear @a");
		use(context, world, "6.5 -60 3.5 180 0", "6.5 -59.4 0.5");
		context.waitForScreen(LampScreen.class);
		slide(context, 7 / 15.0);
		context.takeScreenshot("searchlight-screen");
		check(state(world, lamp).getValue(SearchlightBlock.ROTATION) == 7, "direction set on the screen: " + state(world, lamp));
		context.clickScreenButton("gui.done");
		context.waitForScreen(null);
		run(world, "setblock 6 -60 0 " + MOD + "searchlight[rotation=8,angle=up_15]");
		context.waitTicks(60);
		check(light(world, 6, -51, -33) >= 10, "wall in the beam of the searchlight has light " + light(world, 6, -51, -33));
		run(world, "setblock 6 -60 0 " + MOD + "searchlight[rotation=8,angle=up_15,sweep=60]");
		context.waitTicks(10);
		check(state(world, lamp).getValue(SearchlightBlock.SWEEP) == SearchSweep.NARROW && light(world, 6, -51, -33) == 0, "real light stays behind while the searchlight sweeps: " + light(world, 6, -51, -33));
		run(world, "setblock 6 -60 0 " + MOD + "searchlight[rotation=8,angle=up_15]", "setblock -4 -60 -12 " + MOD + "high_pressure_sodium_lamp[facing=north,angle=0]");
		context.waitTicks(40);
		shot(context, world, "outside", "0 -56 16 180 -12");
		shot(context, world, "searchlight-close", "9.5 -58 3 130 18");
		shot(context, world, "steam-close", "-6 -57 -10 180 -12");
		run(world, "setblock 6 -60 0 " + MOD + "searchlight[rotation=8,angle=up_15,sweep=60]");
		context.waitTicks(60);
		context.waitFor(client -> MovingLights.INSTANCE.litFaces() > 200, 200);
		context.runOnClient(client -> LampEffects.INSTANCE.frameTime());
		for (int i = 0; i < 3; i++) {
			shot(context, world, "sweep-" + i, "0 -56 16 180 -12");
		}
		System.out.println("PERF ns per frame " + context.computeOnClient(client -> LampEffects.INSTANCE.frameTime()));
		shot(context, world, "chimney", "24 -40 -8 150 -14");
		run(world, "time set 6000");
		shot(context, world, "day", "0 -56 16 180 -12");
		check(state(world, new BlockPos(-10, -60, -20)).getValue(ExhaustVentBlock.KIND) == SmokeKind.SMOKE, "vent lost its settings");
	}
}
