package com.kirisamepure.fxwsindustrialblocks.lighting;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Item of the lamps and conduits that are laid in rows. Their ends are hard to hit, so a click on the flat side of one
 * goes on at the end that is nearer, instead of hanging the next one below it. Sneaking does not.
 */
final class RowItem extends BlockItem {
	RowItem(Block block, Properties properties) {
		super(block, properties);
	}

	@Nullable
	@Override
	public BlockPlaceContext updatePlacementContext(BlockPlaceContext context) {
		Direction side = context.getClickedFace();
		BlockPos clicked = context.getClickedPos().relative(side.getOpposite());
		BlockState state = context.getLevel().getBlockState(clicked);
		if (context.replacingClickedOnBlock() || context.isSecondaryUseActive() || !(state.getBlock() instanceof LedTubeBlock || state.getBlock() instanceof ConduitBlock)
				|| state.getValue(ConduitBlock.FACING) != side) {
			return context;
		}
		Vec3 hit = context.getClickLocation().subtract(Vec3.atCenterOf(clicked));
		Direction end = ConduitBlock.side(side, 0);
		for (int i = 1; i < 4; i++) {
			Direction other = ConduitBlock.side(side, i);
			if (hit.dot(other.getUnitVec3()) > hit.dot(end.getUnitVec3())) {
				end = other;
			}
		}
		BlockPos next = clicked.relative(end);
		return context.getLevel().getBlockState(next).canBeReplaced() ? BlockPlaceContext.at(context, next, end) : null;
	}
}
