package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampAngle;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampColor;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampNetworking.UpdateLamp;
import com.kirisamepure.fxwsindustrialblocks.lighting.SodiumLampBlock;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

/** Every click is applied at once. The world behind stays sharp so that the lamp can be watched. */
public final class LampScreen extends Screen {
	private static final int WIDTH = 230;
	private static final int GAP = 4;

	private final BlockPos pos;
	private final boolean tilts;
	private LampColor color;
	private LampAngle angle;

	public LampScreen(BlockPos pos, BlockState state) {
		super(state.getBlock().getName());
		this.pos = pos;
		this.color = state.getValue(LampBlock.COLOR);
		this.tilts = state.hasProperty(SodiumLampBlock.ANGLE);
		this.angle = state.getValueOrElse(SodiumLampBlock.ANGLE, LampAngle.DEG_45);
	}

	private static Component text(String key, Object... args) {
		return Component.translatable("screen." + IndustrialBlocks.MOD_ID + ".lamp." + key, args);
	}

	private int top() {
		return height - (tilts ? 112 : 74);
	}

	@Override
	protected void init() {
		int y = top() + 26;
		LampColor[] colors = LampColor.values();
		for (int i = 0; i < colors.length; i++) {
			LampColor value = colors[i];
			option(i, colors.length, y, text("color." + value.getSerializedName()), value == color, () -> color = value);
		}
		if (tilts) {
			LampAngle[] angles = LampAngle.values();
			for (int i = 0; i < angles.length; i++) {
				LampAngle value = angles[i];
				option(i, angles.length, y + 38, Component.literal(value.degrees() + "°"), value == angle, () -> angle = value);
			}
		}
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
				.bounds((width - 100) / 2, height - 24, 100, 20).build());
	}

	/** One of a row of buttons. The chosen one is pressed in, i.e. inactive. */
	private void option(int index, int count, int y, Component label, boolean chosen, Runnable choose) {
		int size = (WIDTH - GAP * (count - 1)) / count;
		Button button = Button.builder(label, pressed -> {
			choose.run();
			if (ClientPlayNetworking.canSend(UpdateLamp.TYPE)) {
				ClientPlayNetworking.send(new UpdateLamp(pos, color, angle));
			}
			rebuildWidgets();
		}).bounds((width - WIDTH) / 2 + index * (size + GAP), y, size, 20).build();
		button.active = !chosen;
		addRenderableWidget(button);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, title, width / 2, top(), 0xFFFFFFFF);
		graphics.drawCenteredString(font, text("color"), width / 2, top() + 14, 0xFFC0C0C0);
		if (tilts) {
			graphics.drawCenteredString(font, text("angle", angle.degrees()), width / 2, top() + 52, 0xFFC0C0C0);
		}
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill((width - WIDTH) / 2 - 8, top() - 6, (width + WIDTH) / 2 + 8, height, 0xD8101010);
	}

	@Override
	public void tick() {
		if (minecraft.player == null || !minecraft.player.isCreative() || !minecraft.player.canInteractWithBlock(pos, 4.0)
				|| !(minecraft.level.getBlockState(pos).getBlock() instanceof LampBlock)) {
			onClose();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
