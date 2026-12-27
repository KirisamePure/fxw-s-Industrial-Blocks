package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.util.StringRepresentable;

/** Colour of a warning light. */
public enum WarningColor implements StringRepresentable {
	ORANGE("orange", 1.0F, 0.5F, 0.08F),
	RED("red", 1.0F, 0.1F, 0.05F);

	private final String name;
	private final float[] color;

	WarningColor(String name, float... color) {
		this.name = name;
		this.color = color;
	}

	public float[] color() {
		return color;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
