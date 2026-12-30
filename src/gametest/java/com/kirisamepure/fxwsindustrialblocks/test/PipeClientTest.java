package com.kirisamepure.fxwsindustrialblocks.test;

import static com.kirisamepure.fxwsindustrialblocks.test.LedTubeClientTest.use;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.check;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.run;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.shot;
import static com.kirisamepure.fxwsindustrialblocks.test.LightingClientTest.state;

import java.util.Arrays;
import java.util.List;

import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import com.kirisamepure.fxwsindustrialblocks.misc.MiscBlocks;
import com.kirisamepure.fxwsindustrialblocks.misc.PipeBlock;
import com.kirisamepure.fxwsindustrialblocks.misc.ValvePipeBlock;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Pipes: how they join, their clamps and valves, and what all of that looks like. */
public final class PipeClientTest implements FabricClientGameTest {
	private static final String MOD = "fxw-s-industrial-blocks:";
	private static final Direction N = Direction.NORTH;
	private static final Direction E = Direction.EAST;
	private static final Direction S = Direction.SOUTH;
	private static final Direction W = Direction.WEST;
	private static final Direction U = Direction.UP;
	private static final Direction D = Direction.DOWN;

	@Override
	public void runTest(ClientGameTestContext context) {
		// The world of the previous test may still be closing.
		context.waitTicks(40);
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			run(world, "gamemode creative @a", "time set 6000", "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "tp @a 0.5 -60 12.5 180 0");
			world.getClientWorld().waitForChunksRender();
			joins(world);
			valves(world);
			byHand(context, world);
			gallery(context, world);
			items(context, world);
		}
	}

	private static void joins(TestSingleplayerContext world) {
		String pipe = "medium_white_pipe";
		// Straight, with a clamp every five blocks
		lay(world, pipe, new BlockPos(-6, -55, 0), E, E, E, E, E, E, E, E, E, E, E, E);
		for (int x = -6; x <= 5; x++) {
			BlockPos pos = new BlockPos(x, -55, 0);
			arms(world, pos, E, W);
			check(state(world, pos).getValue(PipeBlock.CLAMP) == (x % 5 == 0), "clamp at " + x);
		}
		// Rows side by side stay apart
		lay(world, pipe, new BlockPos(-6, -55, 1), E, E, E);
		arms(world, new BlockPos(-5, -55, 1), E, W);
		arms(world, new BlockPos(-5, -55, 0), E, W);
		// A branch in the middle, a second one, and a corner at the end
		lay(world, pipe, new BlockPos(2, -55, -1), N, N);
		arms(world, new BlockPos(2, -55, 0), E, W, N);
		lay(world, pipe, new BlockPos(2, -55, 1), S, S);
		arms(world, new BlockPos(2, -55, 0), E, W, N, S);
		lay(world, pipe, new BlockPos(5, -54, 0), U, U);
		arms(world, new BlockPos(5, -55, 0), W, U);
		check(!state(world, new BlockPos(5, -55, 0)).getValue(PipeBlock.CLAMP), "clamp on a corner");
		check(Arrays.stream(Direction.values()).filter(side -> (PipeBlock.arms(state(world, new BlockPos(5, -55, 0)).rotate(Rotation.CLOCKWISE_90)) & PipeBlock.bit(side)) != 0).toList().equals(List.of(U, N)), "turned corner");
		// Back again
		run(world, "setblock 2 -55 1 air", "setblock 2 -55 -1 air", "setblock 5 -54 0 air");
		arms(world, new BlockPos(2, -55, 0), E, W);
		arms(world, new BlockPos(5, -55, 0), E, W);
		// Other sizes and colours are not joined
		lay(world, "large_white_pipe", new BlockPos(3, -55, -1), N);
		lay(world, "medium_black_pipe", new BlockPos(1, -55, -1), N);
		arms(world, new BlockPos(3, -55, 0), E, W);
		arms(world, new BlockPos(1, -55, 0), E, W);
		// Two rows that turn together
		lay(world, pipe, new BlockPos(0, -50, 0), E, E, E, E, N, N, N);
		lay(world, pipe, new BlockPos(0, -50, -1), E, E, E, N, N);
		arms(world, new BlockPos(3, -50, 0), W, N);
		arms(world, new BlockPos(2, -50, -1), W, N);
		arms(world, new BlockPos(3, -50, -1), N, S);
		// In water
		run(world, "setblock 0 -48 0 water");
		lay(world, pipe, new BlockPos(0, -48, 0), E);
		check(state(world, new BlockPos(0, -48, 0)).getValue(PipeBlock.WATERLOGGED), "pipe in water");
		// Nothing that a command can make may crash
		run(world, "setblock 0 -46 0 " + MOD + pipe + "[east=false,west=false,north=false,south=false,up=false,down=false]", "setblock 2 -46 0 " + MOD + pipe + "[east=true,west=false,north=false,south=false,up=false,down=false]");
	}

	private static void valves(TestSingleplayerContext world) {
		String pipe = "medium_white_valve_pipe";
		run(world, "fill -8 -56 -8 8 -45 8 air");
		// Below, on an upright one to the right of who places it
		BlockPos flat = new BlockPos(0, -55, 0);
		lay(world, pipe, flat, E);
		check(state(world, flat).getValue(ValvePipeBlock.VALVE) == D, "valve " + state(world, flat));
		arms(world, flat, E, W);
		BlockPos upright = new BlockPos(4, -55, 0);
		lay(world, pipe, upright, U);
		check(state(world, upright).getValue(ValvePipeBlock.VALVE) == E, "upright valve " + state(world, upright));
		arms(world, upright, U, D);
		// No pipe on the side of the valve, but on the others
		lay(world, "medium_white_pipe", flat.below(), D);
		arms(world, flat, E, W);
		arms(world, flat.below(), U, D);
		lay(world, "medium_white_pipe", flat.above(), U);
		arms(world, flat, E, W, U);
		lay(world, "medium_white_pipe", upright.east(), E);
		arms(world, upright, U, D);
		arms(world, upright.east(), E, W);
		// A pipe from below was there first
		lay(world, "medium_white_pipe", new BlockPos(-4, -56, 0), U);
		lay(world, pipe, new BlockPos(-4, -55, 0), E);
		BlockState moved = state(world, new BlockPos(-4, -55, 0));
		check(moved.getValue(ValvePipeBlock.VALVE) == N, "moved valve " + moved);
		arms(world, new BlockPos(-4, -55, 0), E, W, D);
	}

	/** With real clicks, near the end of a pipe and on its middle, and on a valve. */
	private static void byHand(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "fill -8 -60 -8 8 -45 8 air", "item replace entity @a weapon.mainhand with " + MOD + "medium_white_pipe", "setblock 0 -59 -1 stone");
		// On the front of a stone, then on from its end
		use(context, world, "2.5 -60 3.0 180 0", "0.5 -58.5 0.0");
		context.waitTicks(5);
		arms(world, new BlockPos(0, -59, 0), N, S);
		use(context, world, "3.5 -60 0.9 180 0", "0.71 -58.5 0.9");
		context.waitTicks(5);
		arms(world, new BlockPos(0, -59, 1), N, S);
		// A branch from its middle, and a corner
		use(context, world, "3.5 -60 1.5 180 0", "0.71 -58.5 1.5");
		context.waitTicks(5);
		arms(world, new BlockPos(0, -59, 1), N, E);
		arms(world, new BlockPos(1, -59, 1), E, W);
		check(context.computeOnClient(client -> PipeBlock.arms(client.level.getBlockState(new BlockPos(0, -59, 1)))) == (PipeBlock.bit(N) | PipeBlock.bit(E)), "corner on the client");

		// Sneaking with something in the hand turns the valve, past the side where a pipe is joined
		run(world, "fill -8 -60 -8 8 -45 8 air");
		BlockPos pos = new BlockPos(0, -59, 0);
		lay(world, "medium_white_valve_pipe", pos, E);
		lay(world, "medium_white_pipe", pos.north(), N);
		lay(world, "medium_white_pipe", pos.west(), E);
		arms(world, pos, N, W);
		context.getInput().holdKey(options -> options.keyShift);
		for (Direction side : new Direction[] {U, S, E, D}) {
			use(context, world, "0.5 -60 3.5 180 0", "0.5 -58.5 0.5");
			context.waitTicks(5);
			check(state(world, pos).getValue(ValvePipeBlock.VALVE) == side, "valve should be " + side + ": " + state(world, pos));
			arms(world, pos, N, W);
		}
		check(state(world, pos.south()).isAir(), "placed a pipe instead");
		// Only in creative mode
		run(world, "clear @a", "gamemode survival @a");
		use(context, world, "0.5 -60 3.5 180 0", "0.5 -58.5 0.5");
		context.waitTicks(5);
		check(state(world, pos).getValue(ValvePipeBlock.VALVE) == D, "turned in survival mode");
		context.getInput().releaseKey(options -> options.keyShift);
		context.waitTicks(5);
		run(world, "gamemode creative @a");
	}

	private static void gallery(ClientGameTestContext context, TestSingleplayerContext world) {
		run(world, "fill -12 -61 -8 12 -45 8 air", "fill -14 -61 -9 14 -48 -9 bricks", "fill -14 -61 -8 14 -61 8 smooth_stone");
		String[] sizes = {"small", "medium", "large"};
		for (int i = 0; i < 6; i++) {
			String pipe = sizes[i % 3] + (i < 3 ? "_white" : "_black");
			int y = -51 - i % 3 * 3;
			int x = i < 3 ? -12 : 1;
			// Along the wall, a corner down with a valve, a branch and a cross
			lay(world, pipe + "_pipe", new BlockPos(x, y, -8), E, E, E, E, E, E, E, E, E, E);
			lay(world, pipe + "_pipe", new BlockPos(x + 9, y - 1, -8), D);
			lay(world, pipe + "_pipe", new BlockPos(x + 2, y - 1, -8), D);
			lay(world, pipe + "_pipe", new BlockPos(x + 6, y - 1, -8), D);
			lay(world, pipe + "_pipe", new BlockPos(x + 6, y + 1, -8), U);
			run(world, "setblock " + (x + 4) + " " + y + " -8 air");
			lay(world, pipe + "_valve_pipe", new BlockPos(x + 4, y, -8), E);
		}
		shot(context, world, "pipes-white", "-7.0 -54.5 1.5 180 0");
		shot(context, world, "pipes-black", "6.0 -54.5 1.5 180 0");
		shot(context, world, "pipes-white-close", "-4.5 -56.5 -4.0 150 25");
		shot(context, world, "pipes-valve-close", "-6.7 -56.8 -6.0 145 -12");

		// Side by side on the floor, turning together, one of them upright
		run(world, "fill -14 -60 -8 14 -48 8 air");
		for (int i = 0; i < 3; i++) {
			Direction[] row = new Direction[9 - i];
			Arrays.fill(row, E);
			lay(world, "medium_white_pipe", new BlockPos(-6, -60, 2 - i), row);
			for (int z = 1 - i; z >= -7; z--) {
				lay(world, "medium_white_pipe", new BlockPos(2 - i, -60, z), N);
			}
		}
		lay(world, "large_black_pipe", new BlockPos(6, -60, -8), U, U, U, U, U, U, U, U, U, U, U);
		lay(world, "large_white_pipe", new BlockPos(7, -60, -8), U, U, U, U, U, U, U, U, U, U, U);
		lay(world, "small_white_pipe", new BlockPos(8, -60, -8), U, U, U, U, U, U, U, U, U, U, U);
		shot(context, world, "pipes-side-by-side", "1.5 -56.0 5.5 180 35");
		shot(context, world, "pipes-upright", "7.5 -57.5 -3.5 180 10");

		// Corners in all directions with valves
		run(world, "fill -14 -60 -8 14 -48 8 air");
		for (int i = 0; i < 3; i++) {
			int x = -5 + i * 4;
			String pipe = sizes[i] + "_white";
			lay(world, pipe + "_pipe", new BlockPos(x, -58, 0), S);
			lay(world, pipe + "_pipe", new BlockPos(x + 1, -58, -1), E);
			lay(world, pipe + "_valve_pipe", new BlockPos(x, -58, -1), E);
			lay(world, pipe + "_pipe", new BlockPos(x, -55, 0), S);
			lay(world, pipe + "_pipe", new BlockPos(x + 1, -55, -1), E);
			lay(world, pipe + "_pipe", new BlockPos(x, -56, -1), D);
			lay(world, pipe + "_pipe", new BlockPos(x, -55, -1), E);
			lay(world, pipe + "_valve_pipe", new BlockPos(x, -53, -1), U);
		}
		shot(context, world, "pipes-corners", "1.0 -55.0 4.8 180 12");
		shot(context, world, "pipes-corners-below", "0.5 -60.0 3.2 180 -20");
	}

	private static void items(ClientGameTestContext context, TestSingleplayerContext world) {
		context.waitTicks(5);
		context.setScreen(() -> {
			var client = net.minecraft.client.Minecraft.getInstance();
			return new CreativeModeInventoryScreen(client.player, client.player.connection.enabledFeatures(), false);
		});
		context.runOnClient(client -> {
			var tab = BuiltInRegistries.CREATIVE_MODE_TAB.getValue(IndustrialBlocks.id("misc"));
			check(tab != null && tab.getDisplayItems().size() == MiscBlocks.pipes().size() && CreativeModeTabs.tabs().contains(tab), "tab of pipes");
			var screen = (net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen) client.screen;
			screen.setSelectedItemGroup(tab);
		});
		context.waitTicks(5);
		context.takeScreenshot("pipes-items");
		context.setScreen(() -> null);
	}

	/** Uses the item on one place after the other, looking north. */
	private static void lay(TestSingleplayerContext world, String pipe, BlockPos start, Direction... path) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			ItemStack before = player.getMainHandItem();
			player.setYRot(180);
			BlockPos pos = start;
			for (int i = 0; i < path.length; i++) {
				pos = i == 0 ? start : pos.relative(path[i]);
				ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(IndustrialBlocks.id(pipe)));
				player.setItemInHand(InteractionHand.MAIN_HAND, stack);
				check(stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), path[i], pos, false))).consumesAction(), "cannot place " + pipe + " at " + pos);
			}
			player.setItemInHand(InteractionHand.MAIN_HAND, before);
		});
	}

	private static void arms(TestSingleplayerContext world, BlockPos pos, Direction... sides) {
		BlockState state = state(world, pos);
		int arms = 0;
		for (Direction side : sides) {
			arms |= PipeBlock.bit(side);
		}
		check(state.getBlock() instanceof PipeBlock && PipeBlock.arms(state) == arms, "expected " + Arrays.toString(sides) + " at " + pos.toShortString() + ": " + state);
	}
}
