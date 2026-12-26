package com.kirisamepure.fxwsindustrialblocks.client.sound;

import com.kirisamepure.fxwsindustrialblocks.SoundBlock;
import com.kirisamepure.fxwsindustrialblocks.SoundBlockEntity;
import com.kirisamepure.fxwsindustrialblocks.SoundBlockSettings;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * The loop of one block. Deliberately not a TickableSoundInstance: the engine moves those back to their own
 * position every tick, which would undo the direction Sound Physics Remastered gives an occluded sound.
 * {@link SoundBlockSounds} updates the channel instead.
 */
final class MachineLoop extends AbstractSoundInstance {
	private static final float FADE_STEP = 0.1F;

	final Vec3 position;
	/** Tick of the last Sound Physics evaluation, owned by {@link SoundPhysicsCompat}. */
	int lastEvaluated;
	private SoundBlockSettings settings;
	private float fade;
	private boolean stopping;

	MachineLoop(SoundBlockEntity block) {
		super(((SoundBlock) block.getBlockState().getBlock()).loop(), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
		position = Vec3.atCenterOf(block.getBlockPos());
		x = position.x;
		y = position.y;
		z = position.z;
		looping = true;
		delay = 0;
		apply(block.settings());
	}

	/** @return whether anything audible changed */
	boolean apply(SoundBlockSettings settings) {
		if (settings.equals(this.settings)) {
			return false;
		}
		this.settings = settings;
		pitch = settings.pitch() / 100.0F;
		return true;
	}

	void setStopping(boolean stopping) {
		this.stopping = stopping;
	}

	/** @return whether the volume changed */
	boolean tickFade() {
		float target = stopping ? 0.0F : 1.0F;
		if (fade == target) {
			return false;
		}
		fade = stopping ? Math.max(0.0F, fade - FADE_STEP) : Math.min(1.0F, fade + FADE_STEP);
		return true;
	}

	boolean isFadedOut() {
		return stopping && fade == 0.0F;
	}

	int range() {
		return settings.range();
	}

	@Override
	public WeighedSoundEvents resolve(SoundManager manager) {
		WeighedSoundEvents events = super.resolve(manager);
		if (sound != null && sound != SoundManager.EMPTY_SOUND && sound != SoundManager.INTENTIONALLY_EMPTY_SOUND) {
			// The engine takes the distance from the sound file entry; this is the only way to make it as long as
			// the player wants without also raising the volume.
			sound = new Sound(sound.getLocation(), sound.getVolume(), sound.getPitch(), sound.getWeight(), Sound.Type.FILE,
					sound.shouldStream(), sound.shouldPreload(), range());
		}
		return events;
	}

	@Override
	public float getVolume() {
		return settings.volume() / 100.0F * fade;
	}

	@Override
	public float getPitch() {
		return pitch;
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}
}
