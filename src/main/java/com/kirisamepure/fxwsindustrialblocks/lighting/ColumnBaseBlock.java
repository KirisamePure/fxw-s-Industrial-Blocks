package com.kirisamepure.fxwsindustrialblocks.lighting;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Plain black post, as thick as the column light on top of it. */
public final class ColumnBaseBlock extends Block {
	public static final MapCodec<ColumnBaseBlock> CODEC = simpleCodec(ColumnBaseBlock::new);

	public ColumnBaseBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected MapCodec<ColumnBaseBlock> codec() {
		return CODEC;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return ColumnLightBlock.SHAPE;
	}
}
