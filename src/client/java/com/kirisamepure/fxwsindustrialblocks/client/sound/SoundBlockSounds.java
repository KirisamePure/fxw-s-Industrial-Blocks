package com.kirisamepure.fxwsindustrialblocks.client.sound;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.kirisamepure.fxwsindustrialblocks.SoundBlockEntity;
import com.kirisamepure.fxwsindustrialblocks.client.mixin.SoundEngineAccessor;
import com.kirisamepure.fxwsindustrialblocks.client.mixin.SoundManagerAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.world.phys.Vec3;

/** Starts, updates and stops the loops of all loaded sound blocks. Runs on the client thread. */
public final class SoundBlockSounds {
	public static final SoundBlockSounds INSTANCE = new SoundBlockSounds();

	/** Extra distance before a loop stops, so walking along the edge does not restart it all the time. */
	private static final double STOP_MARGIN = 2.0;
	/** The engine drops loops when it is out of channels or reloads; that is how often they are tried again. */
	private static final int RETRY_TICKS = 20;

	private final Map<SoundBlockEntity, Playing> blocks = new HashMap<>();
	private final List<MachineLoop> due = new ArrayList<>();
	private int ticks;

	private SoundBlockSounds() {
	}

	private static final class Playing {
		MachineLoop loop;
		int retryAt;
	}

	public void add(SoundBlockEntity block) {
		blocks.putIfAbsent(block, new Playing());
	}

	/** Broken or unloaded: stops at once. */
	public void remove(SoundBlockEntity block) {
		Playing playing = blocks.remove(block);
		if (playing != null && playing.loop != null) {
			Minecraft.getInstance().getSoundManager().stop(playing.loop);
		}
	}

	/** Number of loops the sound engine is playing, for tests and debugging. */
	public int playingCount() {
		Map<?, ?> channels = engine(Minecraft.getInstance()).fxwsib$instanceToChannel();
		return (int) blocks.values().stream().filter(playing -> playing.loop != null && channels.containsKey(playing.loop)).count();
	}

	/** Channel of a playing loop, for tests. */
	public ChannelAccess.ChannelHandle anyChannel(Minecraft client) {
		return blocks.values().stream().map(playing -> engine(client).fxwsib$instanceToChannel().get(playing.loop))
				.filter(Objects::nonNull).findFirst().orElseThrow();
	}

	private static SoundEngineAccessor engine(Minecraft client) {
		return (SoundEngineAccessor) ((SoundManagerAccessor) client.getSoundManager()).fxwsib$soundEngine();
	}

	public void tick(Minecraft client) {
		if (client.level == null) {
			blocks.values().stream().filter(playing -> playing.loop != null).forEach(playing -> client.getSoundManager().stop(playing.loop));
			blocks.clear();
			return;
		}
		if (blocks.isEmpty() || client.isPaused()) {
			return;
		}

		ticks++;
		Vec3 listener = client.gameRenderer.getMainCamera().getPosition();
		SoundEngineAccessor engine = engine(client);
		SoundPhysicsCompat.beginTick(listener);

		for (Iterator<Map.Entry<SoundBlockEntity, Playing>> iterator = blocks.entrySet().iterator(); iterator.hasNext(); ) {
			Map.Entry<SoundBlockEntity, Playing> entry = iterator.next();
			SoundBlockEntity block = entry.getKey();
			Playing playing = entry.getValue();
			if (block.isRemoved() || block.getLevel() != client.level) {
				if (playing.loop != null) {
					client.getSoundManager().stop(playing.loop);
				}
				iterator.remove();
				continue;
			}
			tick(client, engine, listener, block, playing);
		}

		// Longest waiting first, so that none is left out when there are more than fit in a tick.
		due.stream().sorted(Comparator.comparingInt(loop -> loop.lastEvaluated)).limit(SoundPhysicsCompat.MAX_PER_TICK)
				.forEach(loop -> SoundPhysicsCompat.refresh(loop, engine.fxwsib$instanceToChannel().get(loop)));
		due.clear();
	}

	private void tick(Minecraft client, SoundEngineAccessor engine, Vec3 listener, SoundBlockEntity block, Playing playing) {
		// Sound Physics can be set to carry all sounds further.
		double reach = block.settings().range() / SoundPhysicsCompat.attenuationFactor();
		if (playing.loop != null) {
			reach += STOP_MARGIN;
		}
		boolean wanted = block.isActive() && block.settings().volume() > 0
				&& listener.distanceToSqr(Vec3.atCenterOf(block.getBlockPos())) <= reach * reach;

		MachineLoop loop = playing.loop;
		if (loop == null) {
			if (wanted && ticks >= playing.retryAt) {
				playing.retryAt = ticks + RETRY_TICKS;
				playing.loop = new MachineLoop(block);
				client.getSoundManager().play(playing.loop);
			}
			return;
		}

		ChannelAccess.ChannelHandle channel = engine.fxwsib$instanceToChannel().get(loop);
		if (channel == null) {
			playing.loop = null;
			return;
		}

		loop.setStopping(!wanted);
		boolean settingsChanged = loop.apply(block.settings());
		if (loop.tickFade() | settingsChanged) {
			float volume = engine.fxwsib$calculateVolume(loop);
			float pitch = loop.getPitch();
			int range = loop.range();
			channel.execute(source -> {
				source.setVolume(volume);
				if (settingsChanged) {
					source.setPitch(pitch);
					source.linearAttenuation(range);
				}
			});
		}
		if (loop.isFadedOut()) {
			client.getSoundManager().stop(loop);
			playing.loop = null;
			return;
		}

		if (SoundPhysicsCompat.isDue(loop)) {
			due.add(loop);
		}
	}
}
