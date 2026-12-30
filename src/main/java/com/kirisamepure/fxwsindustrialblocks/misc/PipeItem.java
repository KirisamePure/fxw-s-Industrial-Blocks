package com.kirisamepure.fxwsindustrialblocks.misc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Joins pipes when they are placed. The end of a pipe is hard to hit, so a click near an open end goes on from there. */
final class PipeItem extends BlockItem {
	/** From the middle, in blocks. Closer to it a click is for a branch. */
	private static final double END = 0.125;

	private final PipeBlock pipe;

	PipeItem(PipeBlock pipe, Properties properties) {
		super(pipe, properties);
		this.pipe = pipe;
	}

	@Nullable
	@Override
	public BlockPlaceContext updatePlacementContext(BlockPlaceContext context) {
		if (context.replacingClickedOnBlock() || context.isSecondaryUseActive()) {
			return context;
		}
		BlockPos clicked = context.getClickedPos().relative(context.getClickedFace().getOpposite());
		BlockState state = context.getLevel().getBlockState(clicked);
		if (!pipe.isSame(state)) {
			return context;
		}
		int open = PipeBlock.arms(state) & ~PipeBlock.joined(context.getLevel(), clicked, state);
		Vec3 hit = context.getClickLocation().subtract(Vec3.atCenterOf(clicked));
		for (Direction side : Direction.values()) {
			if ((open & PipeBlock.bit(side)) != 0 && hit.dot(side.getUnitVec3()) > END && context.getLevel().getBlockState(clicked.relative(side)).canBeReplaced()) {
				return BlockPlaceContext.at(context, clicked.relative(side), side);
			}
		}
		return context;
	}

	@Override
	protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
		if (!super.placeBlock(context, state)) {
			return false;
		}
		PipeBlock.join(context.getLevel(), context.getClickedPos(), context.replacingClickedOnBlock() ? null : context.getClickedFace().getOpposite());
		return true;
	}
}
