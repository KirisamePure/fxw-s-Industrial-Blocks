package com.kirisamepure.fxwsindustrialblocks.lighting;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;

public enum LampColor implements StringRepresentable {
	YELLOW("yellow"),
	WHITE("white");

	public static final StreamCodec<ByteBuf, LampColor> STREAM_CODEC = ByteBufCodecs.idMapper(
			ByIdMap.continuous(LampColor::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), LampColor::ordinal);

	private final String name;

	LampColor(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
