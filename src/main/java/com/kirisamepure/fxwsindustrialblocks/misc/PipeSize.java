package com.kirisamepure.fxwsindustrialblocks.misc;

import java.util.Locale;

import net.minecraft.util.StringRepresentable;

public enum PipeSize implements StringRepresentable {
	SMALL(2),
	MEDIUM(3.5),
	LARGE(5.5);

	public static final EnumCodec<PipeSize> CODEC = StringRepresentable.fromEnum(PipeSize::values);

	/** In sixteenths of a block, like everything about pipes. */
	private final double radius;

	PipeSize(double radius) {
		this.radius = radius;
	}

	public double radius() {
		return radius;
	}

	/** How far out from the middle the cap of a valve begins. */
	public double capStart() {
		return radius + 0.8;
	}

	public double capEnd() {
		return Math.min(radius + 2.6, 7.9);
	}

	public double capRadius() {
		return radius * 0.85 + 0.6;
	}

	public double clampRadius() {
		return radius + 0.6;
	}

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}
}
