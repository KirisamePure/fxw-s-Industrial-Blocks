package com.kirisamepure.fxwsindustrialblocks.misc;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;

/** A pipe with a short branch that is closed by a cap. */
public final class ValvePipeBlock extends PipeBlock {
	public static final MapCodec<ValvePipeBlock> CODEC = codec(ValvePipeBlock::new);
	public static final EnumProperty<Direction> VALVE = EnumProperty.create("valve", Direction.class);
	/** Once around, then the two sides that are left. */
	private static final Direction[] ORDER = {Direction.DOWN, Direction.NORTH, Direction.UP, Direction.SOUTH, Direction.EAST, Direction.WEST};

	public ValvePipeBlock(PipeSize size, boolean white, Properties properties) {
		super(size, white, properties);
		registerDefaultState(defaultBlockState().setValue(VALVE, Direction.DOWN));
	}

	@Override
	protected MapCodec<ValvePipeBlock> codec() {
		return CODEC;
	}

	@Override
	protected Property<?> extra() {
		return VALVE;
	}

	/** The valve is below, on an upright pipe to the right. If a pipe ends there already, it goes to another side. */
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		BlockState state = super.getStateForPlacement(context);
		int arms = arms(state);
		boolean upright = (arms & (bit(Direction.UP) | bit(Direction.DOWN))) != 0;
		Direction valve = upright ? context.getHorizontalDirection().getClockWise() : Direction.DOWN;
		for (Direction other : ORDER) {
			if (!isMet(context.getLevel(), context.getClickedPos(), valve)) {
				break;
			}
			valve = (arms & bit(other)) == 0 ? other : valve;
		}
		return state.setValue(VALVE, valve);
	}

	private boolean isMet(Level level, BlockPos pos, Direction side) {
		BlockState next = level.getBlockState(pos.relative(side));
		return isSame(next) && (arms(next) & bit(side.getOpposite())) != 0;
	}

	/** Moves the valve to the next side where no pipe is joined. */
	static void turnValve(Level level, BlockPos pos, BlockState state) {
		int joined = joined(level, pos, state);
		int now = 0;
		while (ORDER[now] != state.getValue(VALVE)) {
			now++;
		}
		for (int i = 1; i < ORDER.length; i++) {
			Direction next = ORDER[(now + i) % ORDER.length];
			if ((joined & bit(next)) == 0) {
				BlockState turned = withArms(state.setValue(VALVE, next), arms(state) & ~bit(next));
				level.setBlock(pos, tidy(level, pos, turned), Block.UPDATE_ALL);
				level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3F, 0.8F);
				return;
			}
		}
	}
}
