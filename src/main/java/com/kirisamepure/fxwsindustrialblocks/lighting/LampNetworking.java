package com.kirisamepure.fxwsindustrialblocks.lighting;

import io.netty.buffer.ByteBuf;
import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

public final class LampNetworking {
	private LampNetworking() {
	}

	/** Server to client: open the settings screen. The settings are in the block state, which the client has. */
	public record OpenLampScreen(BlockPos pos) implements CustomPacketPayload {
		public static final Type<OpenLampScreen> TYPE = new Type<>(IndustrialBlocks.id("open_lamp_screen"));
		public static final StreamCodec<ByteBuf, OpenLampScreen> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, OpenLampScreen::pos, OpenLampScreen::new);

		@Override
		public Type<OpenLampScreen> type() {
			return TYPE;
		}
	}

	/** Client to server. The angle is ignored by lamps that cannot be tilted. */
	public record UpdateLamp(BlockPos pos, LampColor color, LampAngle angle) implements CustomPacketPayload {
		public static final Type<UpdateLamp> TYPE = new Type<>(IndustrialBlocks.id("update_lamp"));
		public static final StreamCodec<ByteBuf, UpdateLamp> CODEC = StreamCodec.composite(
				BlockPos.STREAM_CODEC, UpdateLamp::pos, LampColor.STREAM_CODEC, UpdateLamp::color, LampAngle.STREAM_CODEC, UpdateLamp::angle, UpdateLamp::new);

		@Override
		public Type<UpdateLamp> type() {
			return TYPE;
		}
	}

	static void register() {
		PayloadTypeRegistry.playS2C().register(OpenLampScreen.TYPE, OpenLampScreen.CODEC);
		PayloadTypeRegistry.playC2S().register(UpdateLamp.TYPE, UpdateLamp.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(UpdateLamp.TYPE, (payload, context) -> update(context.player(), payload));
	}

	static void openScreen(ServerPlayer player, BlockPos pos) {
		if (ServerPlayNetworking.canSend(player, OpenLampScreen.TYPE)) {
			ServerPlayNetworking.send(player, new OpenLampScreen(pos));
		}
	}

	/** The client is not trusted: everything the screen relies on is checked again here. */
	private static void update(ServerPlayer player, UpdateLamp payload) {
		BlockPos pos = payload.pos();
		if (!player.isCreative() || !player.canInteractWithBlock(pos, 4.0) || !player.level().isLoaded(pos) || !player.level().mayInteract(player, pos)) {
			return;
		}
		BlockState state = player.level().getBlockState(pos);
		if (state.getBlock() instanceof LampBlock) {
			player.level().setBlockAndUpdate(pos, state.setValue(LampBlock.COLOR, payload.color()).trySetValue(SodiumLampBlock.ANGLE, payload.angle()));
		}
	}
}
