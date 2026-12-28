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
import com.kirisamepure.fxwsindustrialblocks.lighting.BollardLightBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.ColumnLightBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LedColor;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightingBlocks;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Bollard lights and column lights along a street. */
public final class PathLightsClientTest implements FabricClientGameTest {
	private static final String MOD = "fxw-s-industrial-blocks:";

	@Override
	public void runTest(ClientGameTestContext context) {
		// The world of the previous test may still be closing.
		context.waitTicks(40);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			run(world, "gamemode creative @a", "time set 18000", "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "tp @a 0.5 -60 12.5 180 0");
			world.getClientWorld().waitForChunksRender();
			column(context, world);
			bollard(context, world);
			street(context, world);
		}
	}

	/** Built by hand: base, then lights on top, then changed as one. */
	private static void column(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "item replace entity @a weapon.mainhand with " + MOD + "column_light_base");
		use(context, world, "0.5 -60 3.5 180 0", "0.5 -60 0.5");
		context.waitTicks(5);
		check(state(world, new BlockPos(0, -60, 0)).is(LightingBlocks.COLUMN_BASE), "base: " + state(world, new BlockPos(0, -60, 0)));
		run(world, "item replace entity @a weapon.mainhand with " + MOD + "column_light");
		use(context, world, "0.5 -58 2.5 180 0", "0.5 -59 0.5");
		context.waitTicks(5);
		BlockState single = state(world, new BlockPos(0, -59, 0));
		check(single.is(LightingBlocks.COLUMN_LIGHT) && single.getValue(ColumnLightBlock.DOWN) && !single.getValue(ColumnLightBlock.UP), "light on its base: " + single);
		// With the light in the hand a click on the light builds, it does not open the screen.
		use(context, world, "0.5 -57 2.5 180 0", "0.5 -58 0.5");
		context.waitTicks(5);
		run(world, "setblock 0 -57 0 " + MOD + "column_light");
		context.waitTicks(5);
		BlockPos middle = new BlockPos(0, -58, 0);
		check(state(world, middle).is(LightingBlocks.COLUMN_LIGHT) && state(world, middle).getValue(ColumnLightBlock.UP) && state(world, middle).getValue(ColumnLightBlock.DOWN), "middle of the column: " + state(world, middle));
		check(light(world, 0, -58, 0) == 15, "column has light " + light(world, 0, -58, 0));

		run(world, "clear @a");
		use(context, world, "0.5 -59 3.5 180 0", "0.5 -57.5 0.5");
		context.waitForScreen(LampScreen.class);
		slide(context, 0.4);
		context.clickScreenButton("screen.fxw-s-industrial-blocks.lamp.color.neutral");
		context.waitTicks(5);
		context.takeScreenshot("path-screen");
		context.clickScreenButton("gui.done");
		context.waitForScreen(null);
		for (int y = -59; y <= -57; y++) {
			BlockState now = state(world, new BlockPos(0, y, 0));
			check(now.getValue(ColumnLightBlock.BRIGHTNESS) == 6 && now.getValue(ColumnLightBlock.COLOR) == LedColor.NEUTRAL, "part of the column at " + y + ": " + now);
		}
		context.waitTicks(20);
		check(halos(context) == 1, "a column has one glow, not " + halos(context));

		run(world, "setblock 0 -58 0 air");
		context.waitTicks(20);
		check(!state(world, new BlockPos(0, -59, 0)).getValue(ColumnLightBlock.UP) && !state(world, new BlockPos(0, -57, 0)).getValue(ColumnLightBlock.DOWN), "column did not notice the gap");
		check(halos(context) == 2, "two parts of a column have " + halos(context) + " glows");
		run(world, "fill 0 -60 0 0 -57 0 air");
		context.waitTicks(20);
		check(halos(context) == 0, "glow stays without a lamp");
	}

	private static void bollard(ClientGameTestContext context, TestSingleplayerContext world) {
		BlockPos pos = new BlockPos(0, -60, 0);
		run(world, "item replace entity @a weapon.mainhand with " + MOD + "bollard_light");
		use(context, world, "0.5 -60 3.5 180 0", "0.5 -60 0.5");
		context.waitTicks(5);
		check(state(world, pos).is(LightingBlocks.BOLLARD_LIGHT) && light(world, 0, -60, 0) == 12, "bollard: " + state(world, pos) + " with light " + light(world, 0, -60, 0));
		run(world, "clear @a");
		use(context, world, "0.5 -60 3.5 180 0", "0.5 -59.5 0.5");
		context.waitForScreen(LampScreen.class);
		slide(context, 0);
		context.clickScreenButton("gui.done");
		context.waitForScreen(null);
		context.waitTicks(20);
		check(state(world, pos).getValue(BollardLightBlock.BRIGHTNESS) == 0 && light(world, 0, -60, 0) == 0 && halos(context) == 0, "bollard that is off: " + state(world, pos));
		run(world, "setblock 0 -60 0 air");
	}

	/** Like the photo: lawn with bollards on the left, paving with column lights on the right. */
	private static void street(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "fill -4 -61 -30 4 -61 14 gray_concrete", "fill 5 -61 -30 14 -61 14 smooth_stone", "fill 9 -60 -30 9 -55 14 stone_bricks");
		for (int z = -24; z <= 4; z += 7) {
			run(world, "setblock -6 -60 " + z + " " + MOD + "bollard_light", "setblock 6 -60 " + z + " " + MOD + "column_light_base",
					"setblock 6 -59 " + z + " " + MOD + "column_light_base", "fill 6 -58 " + z + " 6 -56 " + z + " " + MOD + "column_light");
		}
		run(world, "fill 3 -60 0 3 -57 0 " + MOD + "column_light[color=cool]", "setblock -3 -60 5 " + MOD + "bollard_light[color=warm]", "setblock -1 -60 5 " + MOD + "bollard_light[brightness=0]",
				"item replace entity @a hotbar.0 with " + MOD + "bollard_light", "item replace entity @a hotbar.1 with " + MOD + "column_light", "item replace entity @a hotbar.2 with " + MOD + "column_light_base");
		context.waitTicks(60);
		check(halos(context) == 12, halos(context) + " glows in the street");
		shot(context, world, "path-street", "0.5 -60 14 180 2");
		shot(context, world, "path-column", "3.5 -60 8 215 -8");
		shot(context, world, "path-bollard", "-1.9 -60 7.6 160 30");
		shot(context, world, "path-above", "0.5 -48 8 180 60");
		run(world, "time set 6000");
		context.waitTicks(20);
		shot(context, world, "path-day", "0.5 -60 14 180 2");
		shot(context, world, "path-day-close", "-1.9 -60 7.6 160 30");
	}

	private static int halos(ClientGameTestContext context) {
		return context.computeOnClient(client -> LampEffects.INSTANCE.halos());
	}
}
