package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.util.StringRepresentable;

public enum LedColor implements StringRepresentable {
	COOL("cool", LampStyle.LED_COOL),
	NEUTRAL("neutral", LampStyle.LED_NEUTRAL),
	WARM("warm", LampStyle.LED_WARM);

	private final String name;
	private final LampStyle style;

	LedColor(String name, LampStyle style) {
		this.name = name;
		this.style = style;
	}

	public LampStyle style() {
		return style;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
