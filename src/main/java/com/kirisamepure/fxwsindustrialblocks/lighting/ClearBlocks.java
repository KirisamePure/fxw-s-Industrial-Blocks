package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Tells which blocks light shines through. There is no single sign of glass that all mods share, so any of the
 * usual ones will do, unless the block is made to keep light out, like tinted glass.
 */
public final class ClearBlocks {
	static final int OPAQUE = 15;
	private static final List<TagKey<Block>> TAGS = List.of(tag("c", "glass_blocks"), tag("c", "glass_panes"), tag("minecraft", "impermeable"));
	private static final Map<BlockState, Boolean> KNOWN = new ConcurrentHashMap<>();
	private static volatile Predicate<BlockState> drawnTranslucent = state -> false;

	private ClearBlocks() {
	}

	private static TagKey<Block> tag(String namespace, String path) {
		return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(namespace, path));
	}

	static void register() {
		CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> KNOWN.clear());
	}

	/** Only a client knows how blocks are drawn. */
	public static void setDrawnTranslucent(Predicate<BlockState> predicate) {
		drawnTranslucent = predicate;
		KNOWN.clear();
	}

	public static boolean isClear(BlockState state) {
		return KNOWN.computeIfAbsent(state, ClearBlocks::find);
	}

	private static boolean find(BlockState state) {
		if (state.getLightBlock() >= OPAQUE) {
			return false;
		}
		Block block = state.getBlock();
		return block instanceof HalfTransparentBlock || block instanceof StainedGlassPaneBlock
				|| TAGS.stream().anyMatch(state::is)
				|| state.getSoundType() == SoundType.GLASS && !state.canOcclude()
				|| BuiltInRegistries.BLOCK.getKey(block).getPath().contains("glass")
				|| drawnTranslucent.test(state);
	}
}
