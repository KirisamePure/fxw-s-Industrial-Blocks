package com.kirisamepure.fxwsindustrialblocks.client;

import com.kirisamepure.fxwsindustrialblocks.SoundBlockEntity;
import com.kirisamepure.fxwsindustrialblocks.SoundBlockNetworking.OpenScreen;
import com.kirisamepure.fxwsindustrialblocks.SoundBlocks;
import com.kirisamepure.fxwsindustrialblocks.client.sound.SoundBlockSounds;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;

public final class IndustrialBlocksClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		SoundBlocks.blocks().forEach(block -> BlockRenderLayerMap.putBlock(block, ChunkSectionLayer.CUTOUT));

		ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register((blockEntity, level) -> {
			if (blockEntity instanceof SoundBlockEntity soundBlock) {
				SoundBlockSounds.INSTANCE.add(soundBlock);
			}
		});
		ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((blockEntity, level) -> {
			if (blockEntity instanceof SoundBlockEntity soundBlock) {
				SoundBlockSounds.INSTANCE.remove(soundBlock);
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(SoundBlockSounds.INSTANCE::tick);

		ClientPlayNetworking.registerGlobalReceiver(OpenScreen.TYPE, (payload, context) ->
				context.client().setScreen(new SoundBlockScreen(payload.pos(), payload.settings(), context.client().level)));
	}
}
