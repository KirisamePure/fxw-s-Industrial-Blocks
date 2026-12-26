package com.kirisamepure.fxwsindustrialblocks.lighting;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;

/** How far a lamp is tilted: 0 shines along the ground, 90 straight down. */
public enum LampAngle implements StringRepresentable {
	DEG_0(0), DEG_15(15), DEG_30(30), DEG_45(45), DEG_60(60), DEG_75(75), DEG_90(90);

	public static final StreamCodec<ByteBuf, LampAngle> STREAM_CODEC = ByteBufCodecs.idMapper(
			ByIdMap.continuous(LampAngle::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), LampAngle::ordinal);

	private final int degrees;

	LampAngle(int degrees) {
		this.degrees = degrees;
	}

	public int degrees() {
		return degrees;
	}

	@Override
	public String getSerializedName() {
		return Integer.toString(degrees);
	}
}
