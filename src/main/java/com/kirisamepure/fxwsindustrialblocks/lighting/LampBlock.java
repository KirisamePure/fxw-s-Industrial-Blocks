package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** Something that shines. All settings are block states, so commands and structures keep them. */
public abstract class LampBlock extends BaseEntityBlock {
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	public static final EnumProperty<LampColor> COLOR = EnumProperty.create("color", LampColor.class);

	protected LampBlock(Properties properties) {
		super(properties);
	}

	/** What the settings screen offers, in this order. */
	public abstract List<Property<?>> settings();

	/** The cone that is tinted on the client. Null if it has its own effects, like the lighthouse, or is off. */
	@Nullable
	public LampBeam beam(BlockState state, BlockPos pos) {
		return null;
	}

	public LampStyle style(BlockState state) {
		return state.getValue(COLOR) == LampColor.YELLOW ? LampStyle.YELLOW : LampStyle.WHITE;
	}

	/** How strong the tint is, 0 while the lamp is out. */
	public float strength(BlockState state) {
		return 1;
	}

	/** Whether the cone is lit by {@link LampLights} and visible as a beam. */
	public boolean isFloodlight() {
		return true;
	}

	/** The glow in the air around it, if it has one. */
	@Nullable
	public LampHalo halo(BlockGetter level, BlockState state, BlockPos pos) {
		return null;
	}

	/** Whether light passes: a lamp must not stand in its own light, nor in that of the next one. */
	public static boolean isInLight(BlockState state) {
		return state.getBlock() instanceof LampBlock && !(state.getBlock() instanceof ExhaustVentBlock);
	}

	/** The state with everything that follows from the settings and the surroundings. */
	protected BlockState settle(BlockState state, Level level, BlockPos pos) {
		return state;
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.MODEL;
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new LampBlockEntity(pos, state);
	}

	@Nullable
	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level instanceof ServerLevel && isFloodlight() ? createTickerHelper(type, LightingBlocks.LAMP_BLOCK_ENTITY, LampBlockEntity::serverTick) : null;
	}

	/** With another lamp or pole in hand the player wants to build on, not to open the screen. */
	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (stack.getItem() instanceof BlockItem item && (item.getBlock() instanceof LampBlock || item.getBlock() instanceof LampPoleBlock || item.getBlock() instanceof ColumnBaseBlock || item.getBlock() instanceof ConduitBlock || item.getBlock() instanceof SwitchBlock || item.getBlock() instanceof HangingRodBlock)) {
			return InteractionResult.PASS;
		}
		return super.useItemOn(stack, state, level, pos, player, hand, hit);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!player.isCreative()) {
			return InteractionResult.PASS;
		}
		if (player instanceof ServerPlayer serverPlayer) {
			LampNetworking.openScreen(serverPlayer, pos);
		}
		return InteractionResult.SUCCESS;
	}
}
