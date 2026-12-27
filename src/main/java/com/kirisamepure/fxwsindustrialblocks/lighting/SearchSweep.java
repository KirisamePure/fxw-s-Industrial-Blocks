package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.util.StringRepresentable;

/** How far a searchlight turns to and fro. */
public enum SearchSweep implements StringRepresentable {
	OFF("off", 0),
	NARROW("60", 60),
	WIDE("120", 120);

	private static final double DEGREES_PER_TICK = 0.4;
	private final String name;
	private final int degrees;

	SearchSweep(String name, int degrees) {
		this.name = name;
		this.degrees = degrees;
	}

	public int degrees() {
		return degrees;
	}

	/** Degrees from the middle at a time in ticks. It slows down before it turns back. */
	public double offset(double time) {
		return degrees == 0 ? 0 : degrees / 2.0 * Math.sin(time % period() / period() * Math.PI * 2);
	}

	private double period() {
		return degrees * 2 / DEGREES_PER_TICK;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
