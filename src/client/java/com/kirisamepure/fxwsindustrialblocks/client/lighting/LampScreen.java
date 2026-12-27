package com.kirisamepure.fxwsindustrialblocks.client.lighting;

import java.text.DecimalFormat;
import java.util.List;

import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampNetworking.UpdateLamp;
import com.kirisamepure.fxwsindustrialblocks.lighting.SearchlightBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.SodiumLampBlock;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * One row for each setting of the lamp: a slider for numbers and long lists, buttons for anything else. Changes are applied at once,
 * and the world behind stays sharp so that the lamp can be watched.
 */
public final class LampScreen extends Screen {
	private static final int LABEL = 74;
	private static final int CONTROL = 196;
	private static final int GAP = 3;
	private static final int ROW = 23;
	/** Settings with more values than this get a slider. */
	private static final int MAX_BUTTONS = 7;

	private final BlockPos pos;
	private final List<Property<?>> settings;
	private BlockState state;
	private BlockState sent;

	public LampScreen(BlockPos pos, BlockState state) {
		super(state.getBlock().getName());
		this.pos = pos;
		this.settings = ((LampBlock) state.getBlock()).settings();
		this.state = state;
		this.sent = state;
	}

	private static Component text(String key, Object... args) {
		return Component.translatable("screen." + IndustrialBlocks.MOD_ID + ".lamp." + key, args);
	}

	private int left() {
		return (width - LABEL - CONTROL) / 2;
	}

	private int top() {
		return height - 44 - settings.size() * ROW;
	}

	@Override
	protected void init() {
		int y = top() + 17;
		for (Property<?> setting : settings) {
			if (setting instanceof IntegerProperty || setting.getPossibleValues().size() > MAX_BUTTONS) {
				addRenderableWidget(new Slider<>(left() + LABEL, y, setting));
			} else {
				options(y, setting);
			}
			y += ROW;
		}
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).bounds((width - 100) / 2, y + 2, 100, 20).build());
	}

	/** The chosen button is pressed in, i.e. inactive. */
	private <T extends Comparable<T>> void options(int y, Property<T> setting) {
		List<T> values = setting.getPossibleValues();
		int size = (CONTROL - GAP * (values.size() - 1)) / values.size();
		for (int i = 0; i < values.size(); i++) {
			T value = values.get(i);
			Button button = Button.builder(label(setting, value), pressed -> {
				state = state.setValue(setting, value);
				rebuildWidgets();
			}).bounds(left() + LABEL + i * (size + GAP), y, size, 20).build();
			button.active = !state.getValue(setting).equals(value);
			addRenderableWidget(button);
		}
	}

	private static <T extends Comparable<T>> Component label(Property<T> setting, T value) {
		if (value instanceof Boolean on) {
			return on ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF;
		}
		String name = setting.getName(value);
		if (setting == SearchlightBlock.ROTATION) {
			// As on a compass
			return text("rotation.value", new DecimalFormat("0.#").format((Integer.parseInt(name) * 22.5 + 180) % 360));
		}
		if (value instanceof Integer) {
			return text(setting.getName() + ".value", value);
		}
		return setting == SodiumLampBlock.ANGLE ? Component.literal(name + "°") : text(setting.getName() + "." + name);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, title, width / 2, top() + 3, 0xFFFFFFFF);
		for (int i = 0; i < settings.size(); i++) {
			graphics.drawString(font, text(settings.get(i).getName()), left(), top() + 23 + i * ROW, 0xFFD0D0D0);
		}
	}

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(left() - 8, top() - 3, left() + LABEL + CONTROL + 8, height, 0xD8101010);
	}

	@Override
	public void tick() {
		send();
		if (minecraft.player == null || !minecraft.player.isCreative() || !minecraft.player.canInteractWithBlock(pos, 4.0)
				|| !(minecraft.level.getBlockState(pos).is(state.getBlock()))) {
			onClose();
		}
	}

	private void send() {
		if (state != sent && ClientPlayNetworking.canSend(UpdateLamp.TYPE)) {
			ClientPlayNetworking.send(new UpdateLamp(pos, state));
			sent = state;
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

	private final class Slider<T extends Comparable<T>> extends AbstractSliderButton {
		private final Property<T> setting;
		private final List<T> values;

		private Slider(int x, int y, Property<T> setting) {
			super(x, y, CONTROL, 20, Component.empty(), 0);
			this.setting = setting;
			this.values = setting.getPossibleValues();
			this.value = (double) values.indexOf(state.getValue(setting)) / (values.size() - 1);
			updateMessage();
		}

		private T current() {
			return values.get(Mth.floor(value * (values.size() - 1) + 0.5));
		}

		@Override
		protected void updateMessage() {
			setMessage(label(setting, current()));
		}

		@Override
		protected void applyValue() {
			state = state.setValue(setting, current());
		}
	}
}
