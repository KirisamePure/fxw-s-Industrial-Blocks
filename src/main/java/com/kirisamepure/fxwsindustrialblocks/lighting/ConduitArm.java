package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.util.StringRepresentable;

/** What a conduit does on one of its four sides. */
public enum ConduitArm implements StringRepresentable {
	NONE("none"),
	/** Runs to the edge of the block. */
	PIPE("pipe"),
	/** Runs on into the next block, to the long side of the lamp there. */
	LAMP("lamp"),
	/** Turns at the edge of the block, from the ceiling down the wall or the like. */
	BEND("bend");

	private final String name;

	ConduitArm(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
