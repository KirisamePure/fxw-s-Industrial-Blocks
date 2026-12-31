package com.kirisamepure.fxwsindustrialblocks.test;

import static com.kirisamepure.fxwsindustrialblocks.test.LedTubeClientTest.slide;
import static com.kirisamepure.fxwsindustrialblocks.test.LedTubeClientTest.use;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.check;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.light;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.run;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.shot;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.state;

import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampScreen;
import com.kirisamepure.fxwsindustrialblocks.lighting.ConduitArm;
import com.kirisamepure.fxwsindustrialblocks.lighting.ConduitBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.HangingRodBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LedTubeBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightingBlocks;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Panel lights and the conduits between lamps, in an office at night. */
public final class OfficeClientTest implements FabricClientGameTest {
	private static final String MOD = "fxw-s-industrial-blocks:";

	@Override
	public void runTest(ClientGameTestContext context) {
		// The world of the previous test may still be closing.
		context.waitTicks(40);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			run(world, "gamemode creative @a", "time set 18000", "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "tp @a 0.5 -60 12.5 180 0");
			world.getClientWorld().waitForChunksRender();
			run(world, "fill -7 -61 -12 7 -56 8 white_concrete", "fill -6 -60 -11 6 -57 7 air", "fill -6 -61 -11 6 -61 7 smooth_stone");
			byHand(context, world);
			connections(context, world);
			office(context, world);
			hanging(context, world);
		}
	}

	/** Lamps on rods below a higher ceiling. */
	private static void hanging(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "clear @a", "fill -7 -57 -12 7 -53 8 white_concrete", "fill -6 -60 -11 6 -54 7 air");
		// By hand: a rod on the ceiling, one more below it, a lamp on that, and rods above a lamp that is in the air
		BlockPos rod = new BlockPos(0, -54, 2);
		run(world, "setblock 0 -58 5 barrier", "setblock 3 -58 1 barrier", "item replace entity @a weapon.mainhand with " + MOD + "hanging_rod");
		use(context, world, "0.5 -57 5.5 180 0", "0.5 -53 2.5");
		context.waitTicks(5);
		rod(world, rod, true, true, false);
		use(context, world, "0.5 -57 5.5 180 0", "0.5 -53.5 2.5625");
		context.waitTicks(5);
		rod(world, rod, true, false, false);
		rod(world, rod.below(), false, true, false);
		run(world, "item replace entity @a weapon.mainhand with " + MOD + "led_tube_light");
		use(context, world, "0.5 -57 5.5 180 0", "0.5 -53.5 2.5625");
		context.waitTicks(5);
		BlockState lamp = state(world, rod.below(2));
		check(lamp.is(LightingBlocks.LED_TUBE) && lamp.getValue(LedTubeBlock.FACING) == Direction.DOWN && lamp.getValue(LedTubeBlock.TURNED), "lamp below rods: " + lamp);
		run(world, "setblock 0 -56 1 " + MOD + "led_tube_light[facing=down,turned=true]", "item replace entity @a weapon.mainhand with " + MOD + "hanging_rod");
		use(context, world, "0.5 -60 1.5 180 0", "0.5 -55.19 1.4");
		context.waitTicks(5);
		rod(world, new BlockPos(0, -55, 1), true, true, false);
		use(context, world, "3.5 -57 1.5 90 0", "0.5625 -54.5 1.5");
		context.waitTicks(5);
		rod(world, new BlockPos(0, -54, 1), true, false, false);
		// A conduit beside the upper end, and one on the lower end
		run(world, "setblock 0 -56 2 air", "item replace entity @a weapon.mainhand with " + MOD + "conduit");
		use(context, world, "0.5 -57 5.5 180 0", "0.5 -53.2 2.5625");
		context.waitTicks(5);
		arms(world, rod.south(), Direction.DOWN, ConduitArm.PIPE, ConduitArm.NONE, ConduitArm.PIPE, ConduitArm.NONE);
		rod(world, rod, true, false, false, Direction.SOUTH);
		check(state(world, rod).rotate(Rotation.CLOCKWISE_90).getValue(HangingRodBlock.ARMS.get(Direction.WEST)), "turned rod");
		use(context, world, "0.5 -57 5.5 180 0", "0.5 -54.7 2.5625");
		context.waitTicks(5);
		check(state(world, rod.below(2)).is(LightingBlocks.CONDUIT) && state(world, rod.below(2)).getValue(ConduitBlock.FACING) == Direction.DOWN, "conduit below a rod: " + state(world, rod.below(2)));
		// Below a conduit on the ceiling, by hand
		run(world, "clear @a", "fill -6 -60 -11 6 -54 7 air", "setblock 0 -58 5 barrier", "fill 0 -54 1 0 -54 3 " + MOD + "conduit", "item replace entity @a weapon.mainhand with " + MOD + "hanging_rod");
		use(context, world, "0.5 -57 4.5 180 0", "0.5 -53.094 2.5");
		context.waitTicks(5);
		rod(world, rod.below(), true, true, true);
		run(world, "clear @a", "fill -6 -60 -11 6 -54 7 air");

		// Single tubes, panels in pairs and a row of three, one of them wired along the ceiling
		for (int z = -9; z <= 5; z += 4) {
			run(world, "setblock -4 -54 " + z + " " + MOD + "hanging_rod", "setblock -4 -55 " + z + " " + MOD + "led_tube_light[turned=true]",
					"fill 4 -54 " + z + " 4 -54 " + (z + 1) + " " + MOD + "hanging_rod", "fill 4 -55 " + z + " 4 -55 " + (z + 1) + " " + MOD + "panel_light[turned=true]");
		}
		run(world, "fill -1 -55 -3 1 -54 -3 " + MOD + "hanging_rod", "fill -1 -56 -3 1 -56 -3 " + MOD + "led_tube_light", "fill -4 -54 -8 -4 -54 -6 " + MOD + "conduit");
		rod(world, new BlockPos(-1, -54, -3), true, false, false);
		rod(world, new BlockPos(0, -55, -3), false, true, false);
		arms(world, new BlockPos(-4, -54, -8), Direction.DOWN, ConduitArm.PIPE, ConduitArm.NONE, ConduitArm.PIPE, ConduitArm.NONE);
		rod(world, new BlockPos(-4, -54, -9), true, true, false, Direction.SOUTH);
		rod(world, new BlockPos(-4, -54, -5), true, true, false, Direction.NORTH);
		// Like one from an older version: it does not know the conduit beside it until its lamp is looked at again.
		BlockPos old = new BlockPos(-4, -54, -5);
		world.getServer().runOnServer(server -> server.overworld().setBlock(old, LightingBlocks.HANGING_ROD.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
		context.waitTicks(3);
		rod(world, old, true, true, false, Direction.NORTH);
		// A row on two rods, wired from the side and between them
		run(world, "fill -1 -54 4 1 -54 4 " + MOD + "hanging_rod", "fill -1 -55 4 1 -55 4 " + MOD + "led_tube_light", "fill -3 -54 4 -2 -54 4 " + MOD + "conduit", "setblock 0 -54 4 " + MOD + "conduit");
		rod(world, new BlockPos(-1, -54, 4), true, true, false, Direction.WEST, Direction.EAST);
		rod(world, new BlockPos(1, -54, 4), true, true, false, Direction.WEST);
		context.waitTicks(60);
		shot(context, world, "hanging-wired", "0.2 -57.2 1.6 10 -35");
		shot(context, world, "hanging-room", "0.5 -59.5 7 180 -14");
		shot(context, world, "hanging-tube", "-1.8 -56.8 -3.2 140 -25");
		shot(context, world, "hanging-panel", "2 -56.8 3.2 235 -25");
		shot(context, world, "hanging-row", "0.5 -57.5 0.5 180 -28");
		run(world, "item replace entity @a hotbar.0 with " + MOD + "hanging_rod", "item replace entity @a hotbar.1 with " + MOD + "light_switch", "tp @a 0.5 -60 5 180 0");
		context.waitTicks(10);
		context.takeScreenshot("hanging-item");
	}

	private static void rod(TestSingleplayerContext world, BlockPos pos, boolean top, boolean bottom, boolean conduit, Direction... arms) {
		BlockState state = state(world, pos);
		BlockState wanted = LightingBlocks.HANGING_ROD.defaultBlockState().setValue(HangingRodBlock.TOP, top).setValue(HangingRodBlock.BOTTOM, bottom).setValue(HangingRodBlock.CONDUIT, conduit);
		for (Direction arm : arms) {
			wanted = wanted.setValue(HangingRodBlock.ARMS.get(arm), true);
		}
		check(state.equals(wanted), "rod at " + at(pos) + ": " + state);
	}

	private static void byHand(ClientGameTestContext context, TestSingleplayerContext world) {
		BlockPos panel = new BlockPos(2, -57, 4);
		run(world, "item replace entity @a weapon.mainhand with " + MOD + "panel_light");
		use(context, world, "2.5 -60 6.4 180 0", "2.5 -56 4.5");
		context.waitTicks(5);
		BlockState placed = state(world, panel);
		check(placed.is(LightingBlocks.PANEL_LIGHT) && placed.getValue(LedTubeBlock.FACING) == Direction.DOWN && placed.getValue(LedTubeBlock.TURNED), "panel on the ceiling: " + placed);
		check(light(world, 2, -57, 4) == 15, "panel has light " + light(world, 2, -57, 4));

		// On the end of the panel, then on the end of the conduit, then a lamp on that one's end.
		run(world, "item replace entity @a weapon.mainhand with " + MOD + "conduit", "setblock 2 -60 7 barrier", "setblock 2 -60 0 barrier");
		use(context, world, "2.5 -59 7.2 180 0", "2.5 -56.06 5.0");
		context.waitTicks(5);
		arms(world, new BlockPos(2, -57, 5), Direction.DOWN, ConduitArm.PIPE, ConduitArm.NONE, ConduitArm.PIPE, ConduitArm.NONE);
		use(context, world, "2.5 -59 7.7 180 0", "2.5 -56.05 6.0");
		context.waitTicks(5);
		arms(world, new BlockPos(2, -57, 6), Direction.DOWN, ConduitArm.PIPE, ConduitArm.NONE, ConduitArm.PIPE, ConduitArm.NONE);
		run(world, "setblock 2 -57 3 " + MOD + "conduit", "item replace entity @a weapon.mainhand with " + MOD + "led_tube_light");
		use(context, world, "2.5 -59 0.8 0 0", "2.5 -56.05 3.0");
		context.waitTicks(5);
		BlockState tube = state(world, new BlockPos(2, -57, 2));
		check(tube.is(LightingBlocks.LED_TUBE) && tube.getValue(LedTubeBlock.FACING) == Direction.DOWN && tube.getValue(LedTubeBlock.TURNED), "tube on the end of a conduit: " + tube);

		// On the bottom of the tube, near its other end
		use(context, world, "2.5 -59 0.8 180 0", "2.5 -56.19 2.2");
		context.waitTicks(5);
		check(state(world, new BlockPos(2, -57, 1)).equals(tube) && state(world, new BlockPos(2, -58, 2)).isAir(), "the row goes on: " + state(world, new BlockPos(2, -57, 1)) + ", below it " + state(world, new BlockPos(2, -58, 2)));
		run(world, "clear @a", "fill 2 -60 0 2 -60 7 air");
		use(context, world, "2.5 -60 6.4 180 0", "2.5 -56.1 4.5");
		context.waitForScreen(LampScreen.class);
		slide(context, 0.4);
		context.waitTicks(5);
		context.takeScreenshot("office-screen");
		context.clickScreenButton("gui.done");
		context.waitForScreen(null);
		check(state(world, panel).getValue(LedTubeBlock.BRIGHTNESS) == 6 && state(world, panel).getLightEmission() == 6, "dimmed panel: " + state(world, panel));
		run(world, "fill -6 -57 -11 6 -57 7 air");
	}

	private static void connections(ClientGameTestContext context, TestSingleplayerContext world) {
		// Alone, along x
		run(world, "setblock 0 -57 0 " + MOD + "conduit[first=none,second=pipe,third=none,fourth=pipe]");
		arms(world, new BlockPos(0, -57, 0), Direction.DOWN, ConduitArm.NONE, ConduitArm.PIPE, ConduitArm.NONE, ConduitArm.PIPE);
		// Next to the long side of a lamp, first alone and then as part of a run that passes it
		run(world, "setblock 1 -57 0 " + MOD + "panel_light[facing=down,turned=true]");
		arms(world, new BlockPos(0, -57, 0), Direction.DOWN, ConduitArm.NONE, ConduitArm.LAMP, ConduitArm.NONE, ConduitArm.PIPE);
		run(world, "setblock 0 -57 1 " + MOD + "conduit");
		arms(world, new BlockPos(0, -57, 0), Direction.DOWN, ConduitArm.NONE, ConduitArm.LAMP, ConduitArm.PIPE, ConduitArm.NONE);
		run(world, "setblock 0 -57 -1 " + MOD + "conduit");
		arms(world, new BlockPos(0, -57, 0), Direction.DOWN, ConduitArm.PIPE, ConduitArm.NONE, ConduitArm.PIPE, ConduitArm.NONE);
		run(world, "setblock -1 -57 0 " + MOD + "conduit");
		arms(world, new BlockPos(0, -57, 0), Direction.DOWN, ConduitArm.PIPE, ConduitArm.NONE, ConduitArm.PIPE, ConduitArm.PIPE);
		run(world, "fill -1 -57 -1 1 -57 1 air");

		// From the ceiling down each of the walls
		for (Direction wall : Direction.Plane.HORIZONTAL) {
			BlockPos corner = new BlockPos(wall.getStepX() * 6, -57, wall == Direction.NORTH ? -11 : wall == Direction.SOUTH ? 7 : 0);
			BlockPos before = corner.relative(wall.getOpposite());
			run(world, "setblock " + at(corner) + " " + MOD + "conduit[facing=down]", "setblock " + at(before) + " " + MOD + "conduit[facing=down]",
					"setblock " + at(corner.below()) + " " + MOD + "conduit[facing=" + wall.getOpposite() + "]");
			BlockState bend = state(world, corner);
			int arm = wall.getOpposite().get2DDataValue();
			check(bend.getValue(ConduitBlock.ARMS.get(arm)) == ConduitArm.BEND && bend.getValue(ConduitBlock.ARMS.get((arm + 2) % 4)) == ConduitArm.PIPE, "corner in the " + wall + ": " + bend);
			arms(world, corner.below(), wall.getOpposite(), ConduitArm.PIPE, ConduitArm.NONE, ConduitArm.PIPE, ConduitArm.NONE);
			// Turned and mirrored in a structure it is still the same thing.
			for (Rotation rotation : Rotation.values()) {
				Direction turned = rotation.rotate(wall);
				check(bend.rotate(rotation).getValue(ConduitBlock.ARMS.get(turned.getOpposite().get2DDataValue())) == ConduitArm.BEND, rotation + " of " + bend + ": " + bend.rotate(rotation));
			}
			Direction mirrored = Mirror.LEFT_RIGHT.mirror(wall);
			check(bend.mirror(Mirror.LEFT_RIGHT).getValue(ConduitBlock.ARMS.get(mirrored.getOpposite().get2DDataValue())) == ConduitArm.BEND, "mirrored " + bend);
		}
		context.waitTicks(20);
		shot(context, world, "office-corners", "0.5 -59 6.9 150 -25");
		run(world, "fill -6 -60 -11 6 -57 7 air");
	}

	/** Rows of panels on the left and tubes on the right, wired up to a box on the wall. */
	private static void office(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "fill -3 -57 -10 -3 -57 6 " + MOD + "conduit", "fill 3 -57 -10 3 -57 6 " + MOD + "conduit", "fill -6 -57 -11 6 -57 -11 " + MOD + "conduit[first=none,second=pipe,third=none,fourth=pipe]",
				"fill 6 -60 -11 6 -58 -11 " + MOD + "conduit[facing=west]", "fill 0 -57 -10 0 -57 -8 " + MOD + "conduit");
		for (int z = -9; z <= 5; z += 4) {
			run(world, "setblock -3 -57 " + z + " " + MOD + "panel_light[turned=true]", "setblock -3 -57 " + (z + 1) + " " + MOD + "panel_light[turned=true]",
					"setblock 3 -57 " + z + " " + MOD + "led_tube_light[turned=true]", "setblock 3 -57 " + (z + 1) + " " + MOD + (z == -1 ? "rusted_led_tube_light" : "led_tube_light") + "[turned=true]");
		}
		run(world, "setblock 0 -57 -7 " + MOD + "panel_light[turned=false,color=warm]", "setblock 0 -57 -3 " + MOD + "panel_light[turned=false,brightness=0]",
				"setblock 0 -58 -11 " + MOD + "panel_light[facing=south,color=neutral]", "setblock -6 -60 -4 " + MOD + "conduit[facing=up]", "setblock -5 -60 -4 " + MOD + "panel_light[facing=up,turned=false]",
				"item replace entity @a hotbar.0 with " + MOD + "panel_light", "item replace entity @a hotbar.1 with " + MOD + "conduit", "item replace entity @a hotbar.2 with " + MOD + "led_tube_light");
		arms(world, new BlockPos(0, -57, -8), Direction.DOWN, ConduitArm.PIPE, ConduitArm.NONE, ConduitArm.LAMP, ConduitArm.NONE);
		context.waitTicks(60);
		shot(context, world, "office-room", "0.5 -59.5 7 180 -8");
		shot(context, world, "office-panel", "-1.4 -58.9 0.5 140 -40");
		shot(context, world, "office-tube", "4.4 -58.9 0.5 205 -40");
		shot(context, world, "office-wall", "3.2 -59.2 -7.5 230 -22");
		shot(context, world, "office-branch", "0.5 -59.2 -5.2 180 -50");
		run(world, "tp @a 0.5 -60 5 180 0");
		context.waitTicks(10);
		context.takeScreenshot("office-items");
	}

	private static String at(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}

	private static void arms(TestSingleplayerContext world, BlockPos pos, Direction facing, ConduitArm... arms) {
		BlockState state = state(world, pos);
		boolean right = state.is(LightingBlocks.CONDUIT) && state.getValue(ConduitBlock.FACING) == facing;
		for (int i = 0; i < 4 && right; i++) {
			right = state.getValue(ConduitBlock.ARMS.get(i)) == arms[i];
		}
		check(right, "conduit at " + at(pos) + ": " + state);
	}
}
