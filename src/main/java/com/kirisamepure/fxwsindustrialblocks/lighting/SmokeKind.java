package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.util.StringRepresentable;

/** What comes out of an exhaust vent. */
public enum SmokeKind implements StringRepresentable {
	STEAM("steam"),
	SMOKE("smoke");

	private final String name;

	SmokeKind(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
