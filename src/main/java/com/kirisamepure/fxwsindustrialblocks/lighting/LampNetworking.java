package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.List;

import io.netty.buffer.ByteBuf;
import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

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

	/** Server to client: all lighthouse lamps around the player, also those in chunks that the client does not have. */
	public record LighthouseList(List<Lighthouses.Entry> lamps) implements CustomPacketPayload {
		public static final Type<LighthouseList> TYPE = new Type<>(IndustrialBlocks.id("lighthouse_list"));
		private static final StreamCodec<ByteBuf, Lighthouses.Entry> ENTRY_CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Lighthouses.Entry::pos,
				ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY), Lighthouses.Entry::state, Lighthouses.Entry::new);
		public static final StreamCodec<ByteBuf, LighthouseList> CODEC = ENTRY_CODEC.apply(ByteBufCodecs.list()).map(LighthouseList::new, LighthouseList::lamps);

		@Override
		public Type<LighthouseList> type() {
			return TYPE;
		}
	}

	/** Client to server: the block with new settings. Everything that is not a setting is ignored. */
	public record UpdateLamp(BlockPos pos, BlockState state) implements CustomPacketPayload {
		public static final Type<UpdateLamp> TYPE = new Type<>(IndustrialBlocks.id("update_lamp"));
		public static final StreamCodec<ByteBuf, UpdateLamp> CODEC = StreamCodec.composite(
				BlockPos.STREAM_CODEC, UpdateLamp::pos, ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY), UpdateLamp::state, UpdateLamp::new);

		@Override
		public Type<UpdateLamp> type() {
			return TYPE;
		}
	}

	static void register() {
		PayloadTypeRegistry.playS2C().register(OpenLampScreen.TYPE, OpenLampScreen.CODEC);
		PayloadTypeRegistry.playS2C().register(LighthouseList.TYPE, LighthouseList.CODEC);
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
		if (state.getBlock() instanceof LampBlock lamp && payload.state().is(lamp)) {
			for (Property<?> setting : lamp.settings()) {
				state = copy(setting, payload.state(), state);
			}
			player.level().setBlockAndUpdate(pos, lamp.settle(state, player.level(), pos));
		}
	}

	private static <T extends Comparable<T>> BlockState copy(Property<T> property, BlockState from, BlockState to) {
		return to.setValue(property, from.getValue(property));
	}
}
