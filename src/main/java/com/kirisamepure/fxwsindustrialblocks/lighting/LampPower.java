package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.util.StringRepresentable;

/** What decides whether something runs. */
public enum LampPower implements StringRepresentable {
	ON("on"),
	OFF("off"),
	REDSTONE("redstone");

	private final String name;

	LampPower(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
