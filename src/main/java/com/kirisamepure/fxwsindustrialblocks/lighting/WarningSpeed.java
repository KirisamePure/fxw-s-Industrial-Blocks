package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.util.StringRepresentable;

/** How fast a warning light turns. */
public enum WarningSpeed implements StringRepresentable {
	SLOW("slow", 30),
	NORMAL("normal", 60),
	FAST("fast", 100);

	private final String name;
	private final int turnsPerMinute;

	WarningSpeed(String name, int turnsPerMinute) {
		this.name = name;
		this.turnsPerMinute = turnsPerMinute;
	}

	/** Degrees per tick. */
	public double turn() {
		return turnsPerMinute * 360 / 1200.0;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
