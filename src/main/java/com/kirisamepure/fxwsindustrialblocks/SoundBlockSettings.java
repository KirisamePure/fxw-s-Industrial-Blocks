package com.kirisamepure.fxwsindustrialblocks;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;

/**
 * What the player sets in the UI. Values are clamped on construction, so anything read from disk or from the
 * network is in range.
 *
 * @param range  distance in blocks at which the sound has faded to silence
 * @param volume percent
 * @param pitch  percent
 */
public record SoundBlockSettings(boolean enabled, int range, int volume, int pitch, RedstoneMode redstone) {
	public static final int MIN_RANGE = 1;
	public static final int MAX_RANGE = 128;
	public static final int MIN_VOLUME = 0;
	public static final int MAX_VOLUME = 100;
	public static final int MIN_PITCH = 50;
	public static final int MAX_PITCH = 200;
	public static final SoundBlockSettings DEFAULT = new SoundBlockSettings(true, 16, 100, 100, RedstoneMode.IGNORED);

	public static final Codec<SoundBlockSettings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.BOOL.optionalFieldOf("enabled", DEFAULT.enabled).forGetter(SoundBlockSettings::enabled),
			Codec.INT.optionalFieldOf("range", DEFAULT.range).forGetter(SoundBlockSettings::range),
			Codec.INT.optionalFieldOf("volume", DEFAULT.volume).forGetter(SoundBlockSettings::volume),
			Codec.INT.optionalFieldOf("pitch", DEFAULT.pitch).forGetter(SoundBlockSettings::pitch),
			RedstoneMode.CODEC.optionalFieldOf("redstone", DEFAULT.redstone).forGetter(SoundBlockSettings::redstone)
	).apply(instance, SoundBlockSettings::new));

	public static final StreamCodec<ByteBuf, SoundBlockSettings> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.BOOL, SoundBlockSettings::enabled,
			ByteBufCodecs.VAR_INT, SoundBlockSettings::range,
			ByteBufCodecs.VAR_INT, SoundBlockSettings::volume,
			ByteBufCodecs.VAR_INT, SoundBlockSettings::pitch,
			RedstoneMode.STREAM_CODEC, SoundBlockSettings::redstone,
			SoundBlockSettings::new);

	public SoundBlockSettings {
		range = Mth.clamp(range, MIN_RANGE, MAX_RANGE);
		volume = Mth.clamp(volume, MIN_VOLUME, MAX_VOLUME);
		pitch = Mth.clamp(pitch, MIN_PITCH, MAX_PITCH);
	}

	public SoundBlockSettings withEnabled(boolean value) {
		return new SoundBlockSettings(value, range, volume, pitch, redstone);
	}

	public SoundBlockSettings withRange(int value) {
		return new SoundBlockSettings(enabled, value, volume, pitch, redstone);
	}

	public SoundBlockSettings withVolume(int value) {
		return new SoundBlockSettings(enabled, range, value, pitch, redstone);
	}

	public SoundBlockSettings withPitch(int value) {
		return new SoundBlockSettings(enabled, range, volume, value, redstone);
	}

	public SoundBlockSettings withRedstone(RedstoneMode value) {
		return new SoundBlockSettings(enabled, range, volume, pitch, value);
	}

	public boolean runs(boolean powered) {
		return enabled && switch (redstone) {
			case IGNORED -> true;
			case HIGH -> powered;
			case LOW -> !powered;
		};
	}

	public enum RedstoneMode implements StringRepresentable {
		IGNORED("ignored"), HIGH("high"), LOW("low");

		public static final Codec<RedstoneMode> CODEC = StringRepresentable.fromEnum(RedstoneMode::values);
		public static final StreamCodec<ByteBuf, RedstoneMode> STREAM_CODEC = ByteBufCodecs.idMapper(
				ByIdMap.continuous(RedstoneMode::ordinal, values(), ByIdMap.OutOfBoundsStrategy.ZERO), RedstoneMode::ordinal);

		private final String name;

		RedstoneMode(String name) {
			this.name = name;
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}
}
