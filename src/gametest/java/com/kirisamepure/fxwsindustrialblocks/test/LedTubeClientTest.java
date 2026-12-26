package com.kirisamepure.fxwsindustrialblocks.test;

import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.check;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.light;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.run;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.shot;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.state;

import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampScreen;
import com.kirisamepure.fxwsindustrialblocks.lighting.LedColor;
import com.kirisamepure.fxwsindustrialblocks.lighting.LedTubeBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightingBlocks;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** LED tubes in a classroom at night. */
public final class LedTubeClientTest implements FabricClientGameTest {
	private static final String MOD = "fxw-s-industrial-blocks:";

	@Override
	public void runTest(ClientGameTestContext context) {
		// The world of the previous test may still be closing.
		context.waitTicks(40);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			run(world, "gamemode creative @a", "time set 18000", "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "tp @a 0.5 -60 12.5 180 0");
			world.getClientWorld().waitForChunksRender();
			ledTubes(context, world);
		}
	}

	static void use(ClientGameTestContext context, TestSingleplayerContext world, String feet, String target) {
		run(world, "tp @a " + feet, "execute as @a at @s anchored eyes run tp @s ~ ~ ~ facing " + target);
		context.waitTicks(3);
		context.getInput().pressKey(options -> options.keyUse);
	}

	/** Clicks a slider at a part of its width. */
	static void slide(ClientGameTestContext context, double part) {
		double[] at = context.computeOnClient(client -> client.screen.children().stream().filter(AbstractSliderButton.class::isInstance).map(AbstractSliderButton.class::cast)
				.findFirst().map(slider -> new double[] {(slider.getX() + 4 + part * (slider.getWidth() - 8)) * client.getWindow().getGuiScale(), (slider.getY() + 10) * client.getWindow().getGuiScale()}).orElseThrow());
		context.getInput().setCursorPos(at[0], at[1]);
		context.getInput().pressMouse(0);
		context.waitTicks(5);
	}

	/** A classroom: new tubes on one side, rusted ones on the other. */
	private static void ledTubes(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "fill -6 -61 -12 6 -56 8 white_concrete", "fill -5 -60 -11 5 -57 7 air", "fill -5 -61 -11 5 -61 7 smooth_stone");
		BlockPos tube = new BlockPos(2, -57, 5);
		run(world, "item replace entity @a weapon.mainhand with " + MOD + "led_tube_light");
		use(context, world, "2.5 -60 6.9 180 0", "2.5 -56 5.5");
		context.waitTicks(5);
		BlockState placed = state(world, tube);
		check(placed.is(LightingBlocks.LED_TUBE) && placed.getValue(LedTubeBlock.FACING) == Direction.DOWN && placed.getValue(LedTubeBlock.TURNED), "tube on the ceiling: " + placed);
		check(light(world, 2, -57, 5) == 15, "tube has light " + light(world, 2, -57, 5));

		run(world, "clear @a");
		use(context, world, "2.5 -60 6.9 180 0", "2.5 -56.1 5.5");
		context.waitForScreen(LampScreen.class);
		slide(context, 0.4);
		context.clickScreenButton("screen.fxw-s-industrial-blocks.lamp.color.warm");
		context.waitTicks(5);
		context.takeScreenshot("led-screen");
		check(state(world, tube).getValue(LedTubeBlock.BRIGHTNESS) == 6 && state(world, tube).getValue(LedTubeBlock.COLOR) == LedColor.WARM, "settings of the tube: " + state(world, tube));
		check(light(world, 2, -57, 5) == 6, "dimmed tube has light " + light(world, 2, -57, 5));
		context.clickScreenButton("options.on");
		context.waitTicks(5);
		check(state(world, tube).getValue(LedTubeBlock.FLICKER), "flicker did not reach the server");
		int changes = 0;
		int dark = 0;
		boolean lit = true;
		for (int i = 0; i < 400; i++) {
			context.waitTick();
			BlockState now = state(world, tube);
			changes += now.getValue(LedTubeBlock.LIT) != lit ? 1 : 0;
			lit = now.getValue(LedTubeBlock.LIT);
			dark += lit ? 0 : 1;
		}
		check(changes >= 6 && dark > 3 && dark < 300, "flicker: " + changes + " changes, dark for " + dark + " of 400 ticks");
		context.clickScreenButton("options.off");
		context.waitTicks(30);
		check(!state(world, tube).getValue(LedTubeBlock.FLICKER) && state(world, tube).getValue(LedTubeBlock.LIT), "tube stays dark after the flicker is off");
		context.clickScreenButton("gui.done");
		context.waitForScreen(null);

		for (int z = -10; z <= 5; z += 5) {
			run(world, "fill 2 -57 " + z + " 2 -57 " + (z + 1) + " " + MOD + "led_tube_light[facing=down,turned=true,color=cool]",
					"fill -3 -57 " + z + " -3 -57 " + (z + 1) + " " + MOD + "rusted_led_tube_light[facing=down,turned=true,color=warm,brightness=" + (z == -5 ? "0" : "12") + "]");
		}
		run(world, "setblock 0 -58 -11 " + MOD + "led_tube_light[facing=south,color=neutral]", "setblock 0 -59 -11 " + MOD + "rusted_led_tube_light[facing=south,color=neutral]");
		context.waitTicks(40);
		shot(context, world, "led-room", "0 -59.6 7 180 -5");
		shot(context, world, "led-close", "-0.4 -58.6 6.4 180 -22");
		run(world, "fill -4 -57 -11 4 -57 7 air", "fill -4 -60 -11 4 -58 -11 air",
				"setblock 1 -59 -11 " + MOD + "led_tube_light[facing=south,turned=true]", "setblock -1 -59 -11 " + MOD + "rusted_led_tube_light[facing=south,turned=false,brightness=6]",
				"setblock 0 -60 -9 " + MOD + "rusted_led_tube_light[facing=up,color=warm]", "setblock -5 -58 -9 " + MOD + "led_tube_light[facing=east,color=neutral]", "setblock 5 -58 -9 " + MOD + "rusted_led_tube_light[facing=west,color=neutral]");
		context.waitTicks(40);
		shot(context, world, "led-walls", "0 -59.6 -4 180 8");
		run(world, "fill -6 -61 -12 6 -56 8 air", "fill -6 -61 -12 6 -61 8 grass_block");
	}
}
