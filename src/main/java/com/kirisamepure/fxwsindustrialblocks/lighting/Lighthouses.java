package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampNetworking.LighthouseList;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Remembers every lighthouse lamp and obstruction light of a dimension and tells players about those around them. They
 * are seen from much further away than the chunks a client gets, and their chunk need not even be loaded on the server.
 */
public final class Lighthouses extends SavedData {
	/** Beams are still seen from the side a little beyond their end. */
	private static final double SYNC_DISTANCE = LighthouseBlock.RANGE + 128;
	private static final int SYNC_INTERVAL = 10;
	private static final SavedDataType<Lighthouses> TYPE = new SavedDataType<>(IndustrialBlocks.MOD_ID + "_lighthouses", Lighthouses::new,
			Entry.CODEC.listOf().xmap(Lighthouses::new, Lighthouses::entries), null);
	private static final Map<ServerPlayer, Sent> SENT = new WeakHashMap<>();

	private final Map<BlockPos, BlockState> lamps = new HashMap<>();

	public record Entry(BlockPos pos, BlockState state) {
		private static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				BlockPos.CODEC.fieldOf("pos").forGetter(Entry::pos), BlockState.CODEC.fieldOf("state").forGetter(Entry::state)).apply(instance, Entry::new));
	}

	private record Sent(ServerLevel level, List<Entry> entries) {
	}

	private Lighthouses() {
	}

	private Lighthouses(List<Entry> entries) {
		entries.forEach(entry -> lamps.put(entry.pos, entry.state));
	}

	private List<Entry> entries() {
		return lamps.entrySet().stream().map(lamp -> new Entry(lamp.getKey(), lamp.getValue())).toList();
	}

	private static Lighthouses of(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(TYPE);
	}

	static void register() {
		ServerTickEvents.END_WORLD_TICK.register(level -> {
			if (level.getGameTime() % SYNC_INTERVAL == 0 && !level.players().isEmpty()) {
				of(level).sync(level);
			}
		});
	}

	/** Called by each lamp while it ticks. */
	static void update(ServerLevel level, BlockPos pos, BlockState state) {
		Lighthouses lighthouses = of(level);
		if (lighthouses.lamps.put(pos, state) != state) {
			lighthouses.setDirty();
		}
	}

	private static boolean isKnown(BlockState state) {
		return state.getBlock() instanceof LighthouseBlock || state.getBlock() instanceof ObstructionLightBlock;
	}

	private void sync(ServerLevel level) {
		// However a lamp was removed, its chunk was loaded then, so it is noticed here at the latest when a player comes by.
		if (lamps.keySet().removeIf(pos -> level.isLoaded(pos) && !isKnown(level.getBlockState(pos)))) {
			setDirty();
		}
		for (ServerPlayer player : level.players()) {
			List<Entry> near = new ArrayList<>();
			lamps.forEach((pos, state) -> {
				if (Math.hypot(pos.getX() - player.getX(), pos.getZ() - player.getZ()) < SYNC_DISTANCE) {
					near.add(new Entry(pos, state));
				}
			});
			Sent sent = new Sent(level, near);
			if (!sent.equals(SENT.get(player)) && ServerPlayNetworking.canSend(player, LighthouseList.TYPE)) {
				SENT.put(player, sent);
				ServerPlayNetworking.send(player, new LighthouseList(near));
			}
		}
	}
}
