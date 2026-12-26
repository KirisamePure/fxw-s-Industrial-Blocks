package com.kirisamepure.fxwsindustrialblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public class SoundBlockEntity extends BlockEntity {
	private SoundBlockSettings settings = SoundBlockSettings.DEFAULT;

	public SoundBlockEntity(BlockPos pos, BlockState state) {
		super(SoundBlocks.blockEntityType(), pos, state);
	}

	public SoundBlockSettings settings() {
		return settings;
	}

	public boolean isActive() {
		return getBlockState().getValue(SoundBlock.ACTIVE);
	}

	/** Server side: stores the settings and sends them to everyone who sees the block. */
	public void applySettings(SoundBlockSettings settings) {
		if (level == null || settings.equals(this.settings)) {
			return;
		}
		this.settings = settings;
		setChanged();
		level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		updateActive();
	}

	void updateActive() {
		if (level == null) {
			return;
		}
		BlockState state = level.getBlockState(worldPosition);
		boolean active = settings.runs(level.hasNeighborSignal(worldPosition));
		if (state.getBlock() instanceof SoundBlock && state.getValue(SoundBlock.ACTIVE) != active) {
			level.setBlock(worldPosition, state.setValue(SoundBlock.ACTIVE, active), Block.UPDATE_CLIENTS);
		}
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		settings = input.read("settings", SoundBlockSettings.CODEC).orElse(SoundBlockSettings.DEFAULT);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.store("settings", SoundBlockSettings.CODEC, settings);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		return saveCustomOnly(registries);
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
