package com.kirisamepure.fxwsindustrialblocks.client;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;

import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import com.kirisamepure.fxwsindustrialblocks.SoundBlockNetworking.UpdateSettings;
import com.kirisamepure.fxwsindustrialblocks.SoundBlockSettings;
import com.kirisamepure.fxwsindustrialblocks.SoundBlockSettings.RedstoneMode;
import com.kirisamepure.fxwsindustrialblocks.client.sound.SoundPhysicsCompat;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/** Changes are sent while the player drags, so they can be heard right away. */
public final class SoundBlockScreen extends Screen {
	private static final int WIDTH = 220;
	private static final int ROW = 24;
	private static final int SEND_INTERVAL = 2;

	private final BlockPos pos;
	private SoundBlockSettings settings;
	private SoundBlockSettings sent;
	private int ticks;

	public SoundBlockScreen(BlockPos pos, SoundBlockSettings settings, Level level) {
		super(level.getBlockState(pos).getBlock().getName());
		this.pos = pos;
		this.settings = settings;
		this.sent = settings;
	}

	private static Component text(String key, Object... args) {
		return Component.translatable("screen." + IndustrialBlocks.MOD_ID + "." + key, args);
	}

	@Override
	protected void init() {
		int x = (width - WIDTH) / 2;
		int y = top();

		addRenderableWidget(CycleButton.onOffBuilder(settings.enabled())
				.create(x, y, WIDTH, 20, text("power"), (button, value) -> settings = settings.withEnabled(value)));
		addRenderableWidget(new Slider(x, y + ROW, SoundBlockSettings.MIN_RANGE, SoundBlockSettings.MAX_RANGE, settings.range(),
				value -> text("range", value), value -> settings = settings.withRange(value)));
		addRenderableWidget(new Slider(x, y + ROW * 2, SoundBlockSettings.MIN_VOLUME, SoundBlockSettings.MAX_VOLUME, settings.volume(),
				value -> text("volume", value), value -> settings = settings.withVolume(value)));
		addRenderableWidget(new Slider(x, y + ROW * 3, SoundBlockSettings.MIN_PITCH, SoundBlockSettings.MAX_PITCH, settings.pitch(),
				value -> text("pitch", value), value -> settings = settings.withPitch(value)));
		addRenderableWidget(CycleButton.<RedstoneMode>builder(mode -> text("redstone." + mode.getSerializedName()))
				.withValues(RedstoneMode.values())
				.withInitialValue(settings.redstone())
				.create(x, y + ROW * 4, WIDTH, 20, text("redstone"), (button, value) -> settings = settings.withRedstone(value)));
		addRenderableWidget(Button.builder(text("reset"), button -> {
			settings = SoundBlockSettings.DEFAULT;
			rebuildWidgets();
		}).bounds(x, y + ROW * 5, WIDTH / 2 - 2, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
				.bounds(x + WIDTH / 2 + 2, y + ROW * 5, WIDTH / 2 - 2, 20).build());
	}

	private int top() {
		return Math.max(24, (height - ROW * 6) / 2);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, title, width / 2, top() - 16, 0xFFFFFFFF);
		graphics.drawCenteredString(font, text("physics." + SoundPhysicsCompat.status()), width / 2, top() + ROW * 6 + 2, 0xFFA0A0A0);
	}

	@Override
	public void tick() {
		if (++ticks % SEND_INTERVAL == 0) {
			send();
		}
		if (minecraft.player == null || !minecraft.player.isCreative() || !minecraft.player.canInteractWithBlock(pos, 4.0)
				|| minecraft.level.getBlockEntity(pos) == null) {
			onClose();
		}
	}

	private void send() {
		if (!settings.equals(sent) && ClientPlayNetworking.canSend(UpdateSettings.TYPE)) {
			ClientPlayNetworking.send(new UpdateSettings(pos, settings));
			sent = settings;
		}
	}

	@Override
	public void removed() {
		send();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private static final class Slider extends AbstractSliderButton {
		private final int min;
		private final int max;
		private final IntFunction<Component> label;
		private final IntConsumer onChange;

		private Slider(int x, int y, int min, int max, int current, IntFunction<Component> label, IntConsumer onChange) {
			super(x, y, WIDTH, 20, label.apply(current), (double) (current - min) / (max - min));
			this.min = min;
			this.max = max;
			this.label = label;
			this.onChange = onChange;
		}

		private int current() {
			return Mth.floor(Mth.lerp(value, min, max) + 0.5);
		}

		@Override
		protected void updateMessage() {
			setMessage(label.apply(current()));
		}

		@Override
		protected void applyValue() {
			onChange.accept(current());
		}
	}
}
