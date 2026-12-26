package com.kirisamepure.fxwsindustrialblocks;

import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

public final class SoundBlockNetworking {
	private SoundBlockNetworking() {
	}

	/** Server to client: open the settings screen. */
	public record OpenScreen(BlockPos pos, SoundBlockSettings settings) implements CustomPacketPayload {
		public static final Type<OpenScreen> TYPE = new Type<>(IndustrialBlocks.id("open_screen"));
		public static final StreamCodec<ByteBuf, OpenScreen> CODEC = StreamCodec.composite(
				BlockPos.STREAM_CODEC, OpenScreen::pos, SoundBlockSettings.STREAM_CODEC, OpenScreen::settings, OpenScreen::new);

		@Override
		public Type<OpenScreen> type() {
			return TYPE;
		}
	}

	/** Client to server: the player changed something in the settings screen. */
	public record UpdateSettings(BlockPos pos, SoundBlockSettings settings) implements CustomPacketPayload {
		public static final Type<UpdateSettings> TYPE = new Type<>(IndustrialBlocks.id("update_settings"));
		public static final StreamCodec<ByteBuf, UpdateSettings> CODEC = StreamCodec.composite(
				BlockPos.STREAM_CODEC, UpdateSettings::pos, SoundBlockSettings.STREAM_CODEC, UpdateSettings::settings, UpdateSettings::new);

		@Override
		public Type<UpdateSettings> type() {
			return TYPE;
		}
	}

	static void register() {
		PayloadTypeRegistry.playS2C().register(OpenScreen.TYPE, OpenScreen.CODEC);
		PayloadTypeRegistry.playC2S().register(UpdateSettings.TYPE, UpdateSettings.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(UpdateSettings.TYPE, (payload, context) -> update(context.player(), payload));
	}

	static void openScreen(ServerPlayer player, SoundBlockEntity blockEntity) {
		if (ServerPlayNetworking.canSend(player, OpenScreen.TYPE)) {
			ServerPlayNetworking.send(player, new OpenScreen(blockEntity.getBlockPos(), blockEntity.settings()));
		}
	}

	/** The client is not trusted: everything the screen relies on is checked again here. */
	private static void update(ServerPlayer player, UpdateSettings payload) {
		BlockPos pos = payload.pos();
		if (player.isCreative()
				&& player.canInteractWithBlock(pos, 4.0)
				&& player.level().isLoaded(pos)
				&& player.level().mayInteract(player, pos)
				&& player.level().getBlockEntity(pos) instanceof SoundBlockEntity blockEntity) {
			blockEntity.applySettings(payload.settings());
		}
	}
}
