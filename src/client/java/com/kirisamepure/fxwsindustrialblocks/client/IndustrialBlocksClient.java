package com.kirisamepure.fxwsindustrialblocks.client;

import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import com.kirisamepure.fxwsindustrialblocks.SoundBlockEntity;
import com.kirisamepure.fxwsindustrialblocks.SoundBlockNetworking.OpenScreen;
import com.kirisamepure.fxwsindustrialblocks.SoundBlocks;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.FlashlightTint;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampEffects;
import com.kirisamepure.fxwsindustrialblocks.lighting.ClearBlocks;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampNetworking.LighthouseList;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LighthouseEffects;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampHeadModel;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampRenderer;
import com.kirisamepure.fxwsindustrialblocks.client.lighting.LampScreen;
import com.kirisamepure.fxwsindustrialblocks.client.misc.PipeModel;
import com.kirisamepure.fxwsindustrialblocks.client.sound.SoundBlockSounds;
import com.kirisamepure.fxwsindustrialblocks.lighting.FlashlightItem;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlock;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampBlockEntity;
import com.kirisamepure.fxwsindustrialblocks.lighting.LampNetworking.OpenLampScreen;
import com.kirisamepure.fxwsindustrialblocks.lighting.LightingBlocks;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.color.item.ItemTintSources;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.state.BlockState;

public final class IndustrialBlocksClient implements ClientModInitializer {
	/** The key has switched a flashlight and is still held down. */
	private static boolean switched;

	@Override
	public void onInitializeClient() {
		ItemTintSources.ID_MAPPER.put(IndustrialBlocks.id("flashlight"), FlashlightTint.CODEC);
		SoundBlocks.blocks().forEach(block -> BlockRenderLayerMap.putBlock(block, ChunkSectionLayer.CUTOUT));

		ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register((blockEntity, level) -> {
			if (blockEntity instanceof SoundBlockEntity soundBlock) {
				SoundBlockSounds.INSTANCE.add(soundBlock);
			} else if (blockEntity instanceof LampBlockEntity lamp) {
				LampEffects.INSTANCE.add(lamp);
			}
		});
		ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((blockEntity, level) -> {
			if (blockEntity instanceof SoundBlockEntity soundBlock) {
				SoundBlockSounds.INSTANCE.remove(soundBlock);
			} else if (blockEntity instanceof LampBlockEntity lamp) {
				LampEffects.INSTANCE.remove(lamp);
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(SoundBlockSounds.INSTANCE::tick);

		ClientPlayNetworking.registerGlobalReceiver(OpenScreen.TYPE, (payload, context) ->
				context.client().setScreen(new SoundBlockScreen(payload.pos(), payload.settings(), context.client().level)));

		LampHeadModel.register();
		PipeModel.register();
		BlockEntityRenderers.register(LightingBlocks.LAMP_BLOCK_ENTITY, LampRenderer::new);
		ClientPlayNetworking.registerGlobalReceiver(LighthouseList.TYPE, (payload, context) -> LighthouseEffects.INSTANCE.receive(context.client().level, payload.lamps()));
		ClearBlocks.setDrawnTranslucent(state -> ItemBlockRenderTypes.getChunkRenderType(state) == ChunkSectionLayer.TRANSLUCENT);
		ClientTickEvents.END_CLIENT_TICK.register(LampEffects.INSTANCE::tick);
		// Minecraft uses an item again and again while the key is down, but a switch is only pressed once.
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (!level.isClientSide() || !(player.getItemInHand(hand).getItem() instanceof FlashlightItem)) {
				return InteractionResult.PASS;
			}
			if (switched) {
				return InteractionResult.CONSUME;
			}
			switched = true;
			return InteractionResult.PASS;
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> switched &= client.options.keyUse.isDown());
		ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> LampEffects.INSTANCE.chunkLoaded(chunk.getPos()));
		WorldRenderEvents.BEFORE_TRANSLUCENT.register(LampEffects.INSTANCE::render);
		ClientPlayNetworking.registerGlobalReceiver(OpenLampScreen.TYPE, (payload, context) -> {
			BlockState state = context.client().level.getBlockState(payload.pos());
			if (state.getBlock() instanceof LampBlock) {
				context.client().setScreen(new LampScreen(payload.pos(), state));
			}
		});
	}
}
