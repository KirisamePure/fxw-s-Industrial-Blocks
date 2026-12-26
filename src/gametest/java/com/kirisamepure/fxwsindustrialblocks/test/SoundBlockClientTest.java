package com.kirisamepure.fxwsindustrialblocks.test;

import com.kirisamepure.fxwsindustrialblocks.SoundBlock;
import com.kirisamepure.fxwsindustrialblocks.SoundBlockEntity;
import com.kirisamepure.fxwsindustrialblocks.SoundBlockNetworking.UpdateSettings;
import com.kirisamepure.fxwsindustrialblocks.SoundBlockSettings;
import com.kirisamepure.fxwsindustrialblocks.SoundBlockSettings.RedstoneMode;
import com.kirisamepure.fxwsindustrialblocks.SoundBlocks;
import com.kirisamepure.fxwsindustrialblocks.client.SoundBlockScreen;
import com.kirisamepure.fxwsindustrialblocks.client.sound.SoundBlockSounds;
import com.kirisamepure.fxwsindustrialblocks.client.sound.SoundPhysicsCompat;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;

/** Places the blocks in a flat world (surface at y = -60) and drives them like a player would. */
public final class SoundBlockClientTest implements FabricClientGameTest {
	private static final BlockPos POS = new BlockPos(0, -60, 0);

	@Override
	public void runTest(ClientGameTestContext context) {
		// The test runner mutes the game, and the engine plays nothing at volume 0.
		context.runOnClient(client -> client.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(1.0));
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getServer().runCommand("gamemode creative @a");
			world.getServer().runCommand("tp @a 0.5 -60 3.5 180 25");
			world.getClientWorld().waitForChunksRender();

			placeByHand(context, world);
			settingsScreen(context, world);
			survivalIsLockedOut(context, world);
			redstone(context, world);
			range(context, world);
			soundPhysics(context, world);
			everyBlock(context, world);
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}

	private static void expectPlaying(ClientGameTestContext context, int count, String when) {
		try {
			context.waitFor(client -> SoundBlockSounds.INSTANCE.playingCount() == count, 100);
		} catch (AssertionError e) {
			throw new AssertionError(when + ": expected " + count + " loops, playing " + context.computeOnClient(client -> SoundBlockSounds.INSTANCE.playingCount()
					+ ", client sees " + client.level.getBlockState(POS) + " " + (client.level.getBlockEntity(POS) instanceof SoundBlockEntity block ? block.settings() : null)
					+ ", screen " + client.screen + ", paused " + client.isPaused()), e);
		}
	}

	private static SoundBlockSettings settings(TestSingleplayerContext world) {
		return world.getServer().computeOnServer(server -> ((SoundBlockEntity) server.overworld().getBlockEntity(POS)).settings());
	}

	private static void apply(TestSingleplayerContext world, SoundBlockSettings settings) {
		world.getServer().runOnServer(server -> ((SoundBlockEntity) server.overworld().getBlockEntity(POS)).applySettings(settings));
	}

	private static void placeByHand(ClientGameTestContext context, TestSingleplayerContext world) {
		int yaw = 180;
		// Looking north, the front faces south, towards the player.
		for (Direction front : new Direction[] {Direction.SOUTH, Direction.WEST, Direction.NORTH, Direction.EAST}) {
			world.getServer().runCommand("item replace entity @a weapon.mainhand with fxw-s-industrial-blocks:electric_blast_furnace_sound_block");
			Direction look = front.getOpposite();
			world.getServer().runCommand("tp @a %s -60 %s %s 45".formatted(0.5 - look.getStepX() * 1.6, 0.5 - look.getStepZ() * 1.6, yaw));
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitTicks(5);
			Direction facing = world.getServer().computeOnServer(server -> server.overworld().getBlockState(POS).getOptionalValue(SoundBlock.FACING).orElse(null));
			check(facing == front, "front should face " + front + " but is " + facing);
			expectPlaying(context, 1, "after placing");
			world.getServer().runCommand("setblock 0 -60 0 air");
			expectPlaying(context, 0, "after removing");
			yaw = (yaw + 90) % 360;
		}
		world.getServer().runCommand("clear @a");
		world.getServer().runCommand("tp @a 0.5 -60 3.5 180 25");
		world.getServer().runCommand("setblock 0 -60 0 fxw-s-industrial-blocks:electric_blast_furnace_sound_block[facing=south]");
		expectPlaying(context, 1, "after setblock");
	}

	private static void settingsScreen(ClientGameTestContext context, TestSingleplayerContext world) {
		context.waitTicks(5);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(SoundBlockScreen.class);
		context.takeScreenshot("settings-screen");

		context.clickScreenButton("screen.fxw-s-industrial-blocks.power");
		context.waitTicks(5);
		check(!settings(world).enabled(), "switch did not reach the server");
		expectPlaying(context, 0, "switched off in the screen");
		context.takeScreenshot("settings-screen-off");
		context.clickScreenButton("screen.fxw-s-industrial-blocks.reset");
		expectPlaying(context, 1, "reset in the screen");

		// Drag the range slider to the far right.
		double[] slider = context.computeOnClient(client -> {
			var widget = client.screen.children().stream().filter(net.minecraft.client.gui.components.AbstractSliderButton.class::isInstance)
					.map(net.minecraft.client.gui.components.AbstractWidget.class::cast).findFirst().orElseThrow();
			double scale = client.getWindow().getGuiScale();
			return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale, (widget.getX() + widget.getWidth() - 1) * scale, (widget.getY() + 10) * scale};
		});
		context.getInput().setCursorPos(slider[0], slider[2]);
		context.getInput().holdMouse(0);
		context.waitTick();
		context.getInput().setCursorPos(slider[1], slider[2]);
		context.waitTick();
		context.getInput().releaseMouse(0);
		context.waitTicks(5);
		check(settings(world).range() == SoundBlockSettings.MAX_RANGE, "range slider gave " + settings(world).range());
		context.clickScreenButton("gui.done");
		context.waitForScreen(null);
		check(settings(world).equals(SoundBlockSettings.DEFAULT.withRange(128)), "other settings changed: " + settings(world));
	}

	private static void survivalIsLockedOut(ClientGameTestContext context, TestSingleplayerContext world) {
		SoundBlockSettings before = settings(world);
		world.getServer().runCommand("gamemode survival @a");
		context.waitTicks(5);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		check(context.computeOnClient(client -> client.screen == null), "the screen opened in survival mode");

		// A modified client can send the packet anyway.
		context.runOnClient(client -> ClientPlayNetworking.send(new UpdateSettings(POS, before.withEnabled(false))));
		context.waitTicks(10);
		check(settings(world).equals(before), "the server accepted settings from a survival player");
		world.getServer().runCommand("gamemode creative @a");
		context.waitTicks(5);
	}

	private static void redstone(ClientGameTestContext context, TestSingleplayerContext world) {
		apply(world, SoundBlockSettings.DEFAULT.withRedstone(RedstoneMode.HIGH));
		expectPlaying(context, 0, "no signal");
		world.getServer().runCommand("setblock 1 -60 0 redstone_block");
		expectPlaying(context, 1, "signal");
		apply(world, SoundBlockSettings.DEFAULT.withRedstone(RedstoneMode.LOW));
		expectPlaying(context, 0, "signal, inverted");
		world.getServer().runCommand("setblock 1 -60 0 air");
		expectPlaying(context, 1, "no signal, inverted");
	}

	private static void range(ClientGameTestContext context, TestSingleplayerContext world) {
		apply(world, SoundBlockSettings.DEFAULT.withRange(8));
		world.getServer().runCommand("tp @a 0.5 -60 15.5 180 0");
		expectPlaying(context, 0, "15 blocks away with range 8");
		apply(world, SoundBlockSettings.DEFAULT.withRange(32));
		expectPlaying(context, 1, "15 blocks away with range 32");
		apply(world, SoundBlockSettings.DEFAULT.withVolume(0));
		expectPlaying(context, 0, "volume 0");
		apply(world, SoundBlockSettings.DEFAULT);
		world.getServer().runCommand("tp @a 0.5 -60 3.5 180 25");
		expectPlaying(context, 1, "back again");
	}

	private static void soundPhysics(ClientGameTestContext context, TestSingleplayerContext world) {
		boolean installed = FabricLoader.getInstance().isModLoaded("sound_physics_remastered");
		check(SoundPhysicsCompat.status().equals(installed ? "active" : "missing"), "status is " + SoundPhysicsCompat.status());
		if (!installed) {
			return;
		}
		long before = SoundPhysicsCompat.evaluations();
		float open = directGain(context);
		world.getServer().runCommand("fill -8 -60 2 8 -50 2 white_wool");
		context.waitTicks(60);
		float walled = directGain(context);
		check(SoundPhysicsCompat.evaluations() > before, "Sound Physics never evaluated the playing loop again");
		check(walled < open, "a wool wall should muffle the loop that is already playing: " + open + " -> " + walled);
		world.getServer().runCommand("fill -8 -60 2 8 -50 2 air");
		context.waitTicks(60);
		check(directGain(context) > walled, "removing the wall should clear the loop up again");
		check(SoundPhysicsCompat.status().equals("active"), "evaluation failed");
	}

	private static float directGain(ClientGameTestContext context) {
		return SoundPhysicsProbe.directCutoff(context);
	}

	private static void everyBlock(ClientGameTestContext context, TestSingleplayerContext world) {
		world.getServer().runOnServer(server -> {
			server.overworld().setBlockAndUpdate(POS, Blocks.AIR.defaultBlockState());
			for (int i = 0; i < SoundBlocks.blocks().size(); i++) {
				server.overworld().setBlockAndUpdate(new BlockPos(i % 12 - 6, -60 + i / 12, -4),
						SoundBlocks.blocks().get(i).defaultBlockState().setValue(SoundBlock.FACING, Direction.SOUTH));
			}
		});
		expectPlaying(context, SoundBlocks.blocks().size(), "all blocks");
		context.waitTicks(40);
		world.getServer().runCommand("time set noon");
		world.getServer().runCommand("tp @a 0.5 -58 4.5 180 0");
		context.waitTicks(20);
		context.takeScreenshot("all-blocks");
		world.getServer().runCommand("time set midnight");
		context.waitTicks(20);
		context.takeScreenshot("all-blocks-night");
		world.getServer().runCommand("tp @a 7.5 -57 -8.5 45 15");
		context.waitTicks(20);
		context.takeScreenshot("all-blocks-back");
	}
}
