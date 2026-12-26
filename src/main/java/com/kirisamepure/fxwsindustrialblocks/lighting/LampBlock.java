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

	/** The cone that is tinted on the client. Null for the lighthouse, which has its own effects. */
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
		return level instanceof ServerLevel && isFloodlight() && beam(state, BlockPos.ZERO) != null ? createTickerHelper(type, LightingBlocks.LAMP_BLOCK_ENTITY, LampBlockEntity::serverTick) : null;
	}

	/** With another lamp or pole in hand the player wants to build on, not to open the screen. */
	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (stack.getItem() instanceof BlockItem item && (item.getBlock() instanceof LampBlock || item.getBlock() instanceof LampPoleBlock)) {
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
