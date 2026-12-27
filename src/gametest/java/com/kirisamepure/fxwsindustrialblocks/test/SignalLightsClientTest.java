package com.kirisamepure.fxwsindustrialblocks.test;

import static com.kirisamepure.fxwsindustrialblocks.test.LedTubeClientTest.use;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.check;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.light;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.run;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.shot;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.state;

import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampScreen;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.MovingLights;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.SmokeEffects;
import com.kirisamepure.fxwsindustrialblocks.lighting.ExplosionProofLightBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightingBlocks;
import com.kirisamepure.fxwsindustrialblocks.lighting.WarningColor;
import com.kirisamepure.fxwsindustrialblocks.lighting.WarningLightBlock;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Warning lights, cage lamps and leaking pipes in a machine hall. */
public final class SignalLightsClientTest implements FabricClientGameTest {
	private static final String MOD = "fxw-s-industrial-blocks:";

	@Override
	public void runTest(ClientGameTestContext context) {
		// The world of the previous test may still be closing.
		context.waitTicks(40);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			run(world, "gamemode creative @a", "time set 18000", "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "gamerule randomTickSpeed 0", "tp @a 0.5 -60 5.5 180 0");
			world.getClientWorld().waitForChunksRender();
			hall(context, world);
		}
	}

	private static void hall(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "fill -10 -61 -12 10 -54 10 stone_bricks", "fill -9 -60 -11 9 -55 9 air", "fill -9 -61 -11 9 -61 9 smooth_stone", "fill -3 -60 -5 -3 -56 -5 iron_block");
		// By hand: on the floor, then its settings
		BlockPos lamp = new BlockPos(2, -60, 2);
		run(world, "item replace entity @a weapon.mainhand with " + MOD + "rotating_warning_light");
		use(context, world, "2.5 -60 5.5 180 0", "2.5 -60 2.5");
		context.waitTicks(5);
		check(state(world, lamp).is(LightingBlocks.WARNING_LIGHT) && state(world, lamp).getValue(WarningLightBlock.LIT), "warning light on the floor: " + state(world, lamp));
		context.waitFor(client -> MovingLights.INSTANCE.litFaces() > 100, 200);
		run(world, "clear @a");
		use(context, world, "2.5 -60 5.5 180 0", "2.5 -59.6 2.5");
		context.waitForScreen(LampScreen.class);
		context.clickScreenButton("screen.fxw-s-industrial-blocks.lamp.color.red");
		context.clickScreenButton("screen.fxw-s-industrial-blocks.lamp.power.redstone");
		context.waitTicks(5);
		context.takeScreenshot("warning-screen");
		check(state(world, lamp).getValue(WarningLightBlock.COLOR) == WarningColor.RED && !state(world, lamp).getValue(WarningLightBlock.LIT), "no signal, but the warning light is on: " + state(world, lamp));
		context.clickScreenButton("gui.done");
		context.waitForScreen(null);
		run(world, "setblock 2 -61 2 redstone_block");
		context.waitTicks(3);
		check(state(world, lamp).getValue(WarningLightBlock.LIT), "a signal does not turn on the warning light");
		run(world, "setblock 2 -61 2 smooth_stone");
		context.waitTicks(3);
		check(!state(world, lamp).getValue(WarningLightBlock.LIT), "the warning light stays on without a signal");

		run(world, "setblock 2 -60 2 air", "setblock 5 -57 -11 " + MOD + "rotating_warning_light[facing=south,color=red]", "setblock -6 -60 -8 " + MOD + "rotating_warning_light[color=orange]");
		context.waitTicks(60);
		for (int i = 0; i < 4; i++) {
			shot(context, world, "warning-" + i, "3 -58.4 7.5 160 4");
		}
		run(world, "setblock 5 -57 -11 " + MOD + "rotating_warning_light[facing=south,color=red,power=off,lit=false]", "setblock -6 -60 -8 air");
		for (int z = -10; z <= 8; z += 6) {
			run(world, "setblock -9 -57 " + z + " " + MOD + "explosion_proof_light[facing=east]", "setblock 9 -57 " + z + " " + MOD + "explosion_proof_light[facing=west,color=neutral]");
		}
		run(world, "setblock 0 -55 -3 " + MOD + "explosion_proof_light[facing=down,brightness=6]", "setblock 0 -60 -9 " + MOD + "exhaust_vent[size=small,density=4]", "setblock 9 -59 -4 " + MOD + "exhaust_vent[facing=west,size=small,density=5]",
				"setblock -3 -58 -4 " + MOD + "exhaust_vent[facing=south,size=small,kind=smoke]", "setblock 4 -55 -6 " + MOD + "exhaust_vent[facing=down,size=small,density=5]");
		context.waitTicks(40);
		check(light(world, -9, -57, -10) == 11, "cage lamp has light " + light(world, -9, -57, -10));
		check(context.computeOnClient(client -> SmokeEffects.INSTANCE.drawn()) > 0, "no steam is drawn");
		shot(context, world, "cage-hall", "3 -58.4 7.5 160 4");
		shot(context, world, "cage-close", "-6.6 -57 -8.6 120 8");
		// The one placed next to another one looks the same
		run(world, "item replace entity @a weapon.mainhand with " + MOD + "explosion_proof_light", "setblock 9 -58 5 " + MOD + "explosion_proof_light[facing=west,color=cool,brightness=4]");
		use(context, world, "6 -60 6.5 -90 0", "9.9 -57.5 6.5");
		context.waitTicks(5);
		BlockPos wall = new BlockPos(9, -58, 6);
		check(state(world, wall).is(LightingBlocks.EXPLOSION_PROOF_LIGHT) && state(world, wall).getValue(ExplosionProofLightBlock.FACING) == Direction.WEST
				&& state(world, wall).getValue(ExplosionProofLightBlock.BRIGHTNESS) == 4, "cage lamp by hand: " + state(world, wall));
		run(world, "clear @a", "fill -10 -61 -12 10 -54 10 air", "fill -10 -61 -12 10 -61 10 grass_block");
	}
}
