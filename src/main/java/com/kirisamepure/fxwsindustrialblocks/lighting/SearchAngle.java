package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.util.StringRepresentable;

/** How far a searchlight is tilted. */
public enum SearchAngle implements StringRepresentable {
	UP_60("up_60", -60),
	UP_45("up_45", -45),
	UP_30("up_30", -30),
	UP_15("up_15", -15),
	LEVEL("level", 0),
	DOWN_15("down_15", 15),
	DOWN_30("down_30", 30),
	DOWN_45("down_45", 45),
	DOWN_60("down_60", 60);

	private final String name;
	private final int down;

	SearchAngle(String name, int down) {
		this.name = name;
		this.down = down;
	}

	/** Degrees below the horizon. */
	public int down() {
		return down;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
