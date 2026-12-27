package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.redstone.Orientation;
import org.jetbrains.annotations.Nullable;

/** Can be switched by redstone. Only the client shows what it does, the light in the world stays as it is. */
abstract class SwitchedLampBlock extends MountedLampBlock {
	public static final EnumProperty<LampPower> POWER = EnumProperty.create("power", LampPower.class);
	public static final BooleanProperty LIT = BlockStateProperties.LIT;

	protected SwitchedLampBlock(Properties properties, int radius, int height) {
		super(properties, radius, height);
	}

	@Override
	protected BlockState settle(BlockState state, Level level, BlockPos pos) {
		return state.setValue(LIT, switch (state.getValue(POWER)) {
			case ON -> true;
			case OFF -> false;
			case REDSTONE -> level.hasNeighborSignal(pos);
		});
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return settle(super.getStateForPlacement(context), context.getLevel(), context.getClickedPos());
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
		update(state, level, pos);
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean movedByPiston) {
		update(state, level, pos);
	}

	private void update(BlockState state, Level level, BlockPos pos) {
		BlockState wanted = settle(state, level, pos);
		if (!level.isClientSide() && wanted != state) {
			level.setBlock(pos, wanted, Block.UPDATE_CLIENTS);
		}
	}
}
