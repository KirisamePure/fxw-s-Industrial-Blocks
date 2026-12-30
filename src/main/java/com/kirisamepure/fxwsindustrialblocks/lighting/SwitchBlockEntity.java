package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Remembers when the switch was used, to know which one is right if circuits with different switches are joined. */
public final class SwitchBlockEntity extends BlockEntity {
	private long used;

	public SwitchBlockEntity(BlockPos pos, BlockState state) {
		super(LightingBlocks.SWITCH_BLOCK_ENTITY, pos, state);
	}

	/** In game time, 0 if never. */
	long used() {
		return used;
	}

	void use(long time) {
		used = time;
		setChanged();
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		used = input.getLongOr("used", 0);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putLong("used", used);
	}
}
