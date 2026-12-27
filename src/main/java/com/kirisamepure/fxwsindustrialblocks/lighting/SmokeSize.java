package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.util.StringRepresentable;

/** From a leaking pipe to a chimney. */
public enum SmokeSize implements StringRepresentable {
	SMALL("small", 3, 0.2, 0.8, 50, 1),
	MEDIUM("medium", 9, 0.42, 2.3, 110, 1.25),
	LARGE("large", 24, 0.6, 5.0, 220, 1.6);

	private final String name;
	private final double height;
	private final double start;
	private final double end;
	private final int ticks;
	private final double puffs;

	SmokeSize(String name, double height, double start, double end, int ticks, double puffs) {
		this.name = name;
		this.height = height;
		this.start = start;
		this.end = end;
		this.ticks = ticks;
		this.puffs = puffs;
	}

	public double height() {
		return height;
	}

	/** Radius of a puff when it comes out. */
	public double start() {
		return start;
	}

	/** Radius of a puff when it is gone. */
	public double end() {
		return end;
	}

	/** How long a puff lasts. */
	public int ticks() {
		return ticks;
	}

	/** Factor for the number of puffs. */
	public double puffs() {
		return puffs;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
