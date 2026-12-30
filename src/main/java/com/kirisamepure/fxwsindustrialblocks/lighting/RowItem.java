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
 * goes on at the end that is nearer, instead of hanging the next one below it. A click anywhere on hanging rods is for
 * their lower end. Sneaking does not do any of this.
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
		if (context.replacingClickedOnBlock() || context.isSecondaryUseActive()) {
			return context;
		}
		boolean isRod = getBlock() instanceof HangingRodBlock;
		if (state.getBlock() instanceof HangingRodBlock && !(getBlock() instanceof ConduitBlock)) {
			BlockPlaceContext below = next(context, clicked, Direction.DOWN);
			// No room between the rods and the lamp, but maybe up to the ceiling
			return below == null && isRod ? next(context, clicked, Direction.UP) : below;
		}
		if (isRod) {
			// A lamp that is in the air already gets its rods above it.
			return state.getBlock() instanceof LedTubeBlock && state.getValue(LedTubeBlock.FACING) == Direction.DOWN ? next(context, clicked, Direction.UP) : context;
		}
		if (!(state.getBlock() instanceof LedTubeBlock || state.getBlock() instanceof ConduitBlock)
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

	/** Past all rods in that direction, null if something is in the way. */
	@Nullable
	private static BlockPlaceContext next(BlockPlaceContext context, BlockPos from, Direction direction) {
		BlockPos next = from.relative(direction);
		while (context.getLevel().getBlockState(next).getBlock() instanceof HangingRodBlock) {
			next = next.relative(direction);
		}
		return !context.getLevel().isOutsideBuildHeight(next) && context.getLevel().getBlockState(next).canBeReplaced() ? BlockPlaceContext.at(context, next, direction) : null;
	}
}
