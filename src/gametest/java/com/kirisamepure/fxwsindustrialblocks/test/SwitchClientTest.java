package com.kirisamepure.fxwsindustrialblocks.test;

import static com.kirisamepure.fxwsindustrialblocks.test.LedTubeClientTest.use;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.check;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.light;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.run;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.shot;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.state;

import com.kirisamepure.fxwsindustrialblocks.lighting.ConduitBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LedTubeBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightingBlocks;
import com.kirisamepure.fxwsindustrialblocks.lighting.SwitchBlock;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/** Switches and the lamps that are wired to them, in a room at night. */
public final class SwitchClientTest implements FabricClientGameTest {
	private static final String MOD = "fxw-s-industrial-blocks:";
	private static final String CONDUIT = MOD + "conduit";
	/** On the wall in the east, at the end of the conduits. */
	private static final BlockPos SWITCH = new BlockPos(6, -58, 0);
	private static final BlockPos SECOND = new BlockPos(-1, -57, 4);
	/** Tubes on rods, a panel at the end of a conduit, a row of tubes behind the one that flickers, a panel below a rod. */
	private static final BlockPos[] LAMPS = {new BlockPos(0, -59, -6), new BlockPos(0, -59, -2), new BlockPos(0, -57, 6), new BlockPos(0, -57, -10), new BlockPos(-3, -58, 2)};
	private static final BlockPos FLICKER = new BlockPos(0, -57, -9);
	private static final BlockPos ALONE = new BlockPos(-5, -57, -6);
	/** Its long side is passed by the conduit. */
	private static final BlockPos PASSED = new BlockPos(1, -57, -4);

	@Override
	public void runTest(ClientGameTestContext context) {
		// The world of the previous test may still be closing.
		context.waitTicks(40);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			run(world, "gamemode creative @a", "time set 18000", "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "tp @a 0.5 -60 12.5 180 0");
			world.getClientWorld().waitForChunksRender();
			run(world, "fill -7 -61 -12 7 -56 8 white_concrete", "fill -6 -60 -11 6 -57 7 air", "fill -6 -61 -11 6 -61 7 smooth_stone");
			// Along the ceiling, a branch to the wall and down there
			run(world, "fill 0 -57 -8 0 -57 5 " + CONDUIT, "fill 1 -57 0 6 -57 0 " + CONDUIT + "[first=none,second=pipe,third=none,fourth=pipe]",
					"fill -3 -57 2 -1 -57 2 " + CONDUIT + "[first=none,second=pipe,third=none,fourth=pipe]", "setblock -3 -57 2 " + MOD + "hanging_rod", "setblock -3 -58 2 " + MOD + "panel_light[turned=true]",
					"setblock 0 -58 -6 " + MOD + "hanging_rod", "setblock 0 -59 -6 " + MOD + "led_tube_light", "setblock 0 -58 -2 " + MOD + "hanging_rod", "setblock 0 -59 -2 " + MOD + "rusted_led_tube_light[turned=true]",
					"setblock 0 -57 6 " + MOD + "panel_light[turned=true]", "setblock 0 -57 -9 " + MOD + "led_tube_light[turned=true,flicker=true]", "setblock 0 -57 -10 " + MOD + "led_tube_light[turned=true]",
					"setblock -5 -57 -6 " + MOD + "led_tube_light", "setblock 1 -57 -4 " + MOD + "panel_light[turned=true]");
			switches(context, world);
			changes(context, world);
			loose(context, world);
		}
	}

	private static void switches(ClientGameTestContext context, TestSingleplayerContext world) {
		// By hand, the conduit comes afterwards
		run(world, "item replace entity @a weapon.mainhand with " + MOD + "light_switch");
		use(context, world, "3.5 -60 0.5 270 0", "7 -57.5 0.5");
		context.waitTicks(5);
		BlockState placed = state(world, SWITCH);
		check(placed.is(LightingBlocks.LIGHT_SWITCH) && placed.getValue(SwitchBlock.FACING) == Direction.WEST && placed.getValue(SwitchBlock.ON), "switch on the wall: " + placed);
		check(placed.getValue(SwitchBlock.ARMS.get(0)) && !placed.getValue(SwitchBlock.ARMS.get(2)), "switch below the corner of a conduit: " + placed);
		check(placed.rotate(Rotation.CLOCKWISE_90).getValue(SwitchBlock.FACING) == Direction.NORTH && placed.rotate(Rotation.CLOCKWISE_90).getValue(SwitchBlock.ARMS.get(0)), "turned switch");
		lamps(world, true, "before the switch is used");
		run(world, "clear @a");
		context.waitTicks(40);
		shot(context, world, "switch-on", "3.8 -59.2 7 150 -5");
		run(world, "setblock 5 -60 3 sea_lantern", "setblock 4 -60 -2 sea_lantern");
		shot(context, world, "switch-close-on", "4.9 -59.3 1.0 245 0");
		run(world, "setblock 5 -60 3 air", "setblock 4 -60 -2 air");
		shot(context, world, "switch-rod", "1.8 -59.4 -0.5 145 -15");

		// Off, also in survival mode, with all of them in the same tick
		run(world, "gamemode survival @a");
		press(context, world);
		lamps(world, false, "after the switch was turned off");
		check(!state(world, SWITCH).getValue(SwitchBlock.ON), "the switch did not move");
		context.waitTicks(20);
		// Only from the lamp that is not wired, 11 blocks away
		check(light(world, 0, -57, 6) <= 4, "light left behind: " + light(world, 0, -57, 6));
		flickers(context, world);
		run(world, "gamemode creative @a");
		shot(context, world, "switch-off", "3.8 -59.2 7 150 -5");
		run(world, "setblock 5 -60 3 sea_lantern", "setblock 4 -60 -2 sea_lantern");
		shot(context, world, "switch-close-off", "4.9 -59.3 1.0 245 0");
		run(world, "setblock 5 -60 3 air", "setblock 4 -60 -2 air");
		press(context, world);
		lamps(world, true, "after the switch was turned on");
		flickers(context, world);
		press(context, world);

		// A second switch on the ceiling takes over what the first one says, then each of them turns the other
		run(world, "setblock " + at(SECOND) + " " + MOD + "light_switch[facing=down]");
		context.waitTicks(3);
		lamps(world, false, "after a second switch was added");
		check(!state(world, SECOND).getValue(SwitchBlock.ON) && state(world, SECOND).getValue(SwitchBlock.ARMS.get(1)), "second switch: " + state(world, SECOND));
		use(context, world, "-0.5 -60 6.4 180 0", "-0.5 -56.15 4.5");
		context.waitTicks(3);
		lamps(world, true, "after the second switch was turned on");
		check(state(world, SWITCH).getValue(SwitchBlock.ON), "the first switch does not follow the second");
		press(context, world);
		lamps(world, false, "after the first switch was turned off again");
		check(!state(world, SECOND).getValue(SwitchBlock.ON), "the second switch does not follow the first");
	}

	/** Parts are added and removed while the switch is off. */
	private static void changes(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "setblock 0 -57 7 " + MOD + "panel_light[turned=true]");
		context.waitTicks(3);
		check(!lit(world, new BlockPos(0, -57, 7)), "a new lamp does not follow the switch");
		// Not faulty any more
		run(world, "setblock " + at(FLICKER) + " " + MOD + "led_tube_light[turned=true,lit=false]");
		context.waitTicks(30);
		check(!lit(world, FLICKER), "a lamp that no longer flickers does not follow the switch");
		// Cut off
		run(world, "setblock 0 -57 -1 air");
		context.waitTicks(3);
		check(lit(world, LAMPS[0]) && lit(world, LAMPS[1]) && lit(world, LAMPS[3]) && !lit(world, LAMPS[2]) && !lit(world, LAMPS[4]), "lamps without a switch should be on, the others off");
		run(world, "setblock 0 -57 -1 " + CONDUIT);
		context.waitTicks(3);
		lamps(world, false, "after they were joined again");
		run(world, "setblock " + at(SECOND) + " air");
		context.waitTicks(3);
		lamps(world, false, "with one switch left");
		run(world, "setblock " + at(SWITCH) + " air");
		context.waitTicks(3);
		lamps(world, true, "after the last switch was removed");
	}

	/** A switch in the middle of a wall, wired by hand with a real click on it. */
	private static void loose(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "fill -6 -60 -11 6 -57 7 air", "setblock 2 -58 -11 " + MOD + "light_switch[facing=south]", "item replace entity @a weapon.mainhand with " + CONDUIT);
		use(context, world, "2.5 -60 -8.0 180 0", "2.7 -57.5 -10.844");
		context.waitTicks(5);
		BlockPos next = new BlockPos(3, -58, -11);
		check(state(world, next).is(LightingBlocks.CONDUIT) && state(world, next).getValue(ConduitBlock.FACING) == Direction.SOUTH, "conduit beside the switch: " + state(world, next));
		BlockState wired = state(world, new BlockPos(2, -58, -11));
		check(wired.getValue(SwitchBlock.ON) && wired.getValue(SwitchBlock.ARMS.get(3)) != wired.getValue(SwitchBlock.ARMS.get(1)), "switch beside a conduit: " + wired);
		run(world, "setblock 4 -58 -11 " + MOD + "panel_light[facing=south]", "setblock 1 -58 -11 " + CONDUIT + "[facing=south]", "setblock 0 -58 -11 " + MOD + "light_switch[facing=south]",
				"setblock -2 -60 -9 " + MOD + "light_switch[facing=up]", "setblock -2 -57 -9 " + MOD + "light_switch[facing=down]", "setblock -2 -57 -8 " + CONDUIT, "setblock 0 -60 -8 sea_lantern", "setblock 4 -60 -8 sea_lantern");
		context.waitTicks(20);
		shot(context, world, "switch-walls", "1.0 -59.5 -6.0 180 0");
		run(world, "item replace entity @a hotbar.0 with " + MOD + "light_switch", "item replace entity @a hotbar.1 with " + MOD + "medium_black_pipe", "item replace entity @a hotbar.2 with " + MOD + "large_black_valve_pipe",
				"fill 5 -60 -11 5 -57 -11 " + MOD + "large_black_pipe[up=true,down=true,north=false,south=false]", "tp @a 3.0 -60 -8.6 180 8");
		context.waitTicks(20);
		context.takeScreenshot("switch-items");
	}

	private static void press(ClientGameTestContext context, TestSingleplayerContext world) {
		use(context, world, "3.5 -60 0.5 270 0", "6.85 -57.5 0.5");
		context.waitTicks(3);
	}

	private static void lamps(TestSingleplayerContext world, boolean on, String when) {
		for (BlockPos pos : LAMPS) {
			check(lit(world, pos) == on, "lamp at " + at(pos) + " should be " + (on ? "on " : "off ") + when + ": " + state(world, pos));
		}
		check(lit(world, ALONE) && lit(world, PASSED), "a lamp that is not wired is off " + when);
	}

	private static void flickers(ClientGameTestContext context, TestSingleplayerContext world) {
		int changes = 0;
		boolean lit = lit(world, FLICKER);
		for (int i = 0; i < 300; i++) {
			context.waitTick();
			boolean now = lit(world, FLICKER);
			changes += now == lit ? 0 : 1;
			lit = now;
		}
		check(changes >= 4 && state(world, FLICKER).getValue(LedTubeBlock.FLICKER), "faulty lamp changed " + changes + " times");
	}

	private static boolean lit(TestSingleplayerContext world, BlockPos pos) {
		BlockState state = state(world, pos);
		check(state.getBlock() instanceof LedTubeBlock, "no lamp at " + at(pos) + ": " + state);
		return state.getValue(LedTubeBlock.LIT);
	}

	private static String at(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}
}
