package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.util.StringRepresentable;

public enum LampColor implements StringRepresentable {
	YELLOW("yellow"),
	WHITE("white");

	private final String name;

	LampColor(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
