package com.kirisamepure.fxwsindustrialblocks.misc;

import java.util.ArrayList;
import java.util.List;

import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

public final class MiscBlocks {
	private static final List<PipeBlock> PIPES = new ArrayList<>();

	private MiscBlocks() {
	}

	/** White ones first, each size with its valve pipe behind it. */
	public static List<PipeBlock> pipes() {
		return PIPES;
	}

	public static void register() {
		for (boolean white : new boolean[] {true, false}) {
			for (PipeSize size : PipeSize.values()) {
				String name = size.getSerializedName() + (white ? "_white" : "_black");
				pipe(name + "_pipe", size, white, PipeBlock::new);
				pipe(name + "_valve_pipe", size, white, ValvePipeBlock::new);
			}
		}
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, IndustrialBlocks.id("misc"), FabricItemGroup.builder()
				.title(Component.translatable("itemGroup." + IndustrialBlocks.MOD_ID + ".misc"))
				.icon(() -> new ItemStack(PIPES.get(3)))
				.displayItems((parameters, output) -> PIPES.forEach(output::accept))
				.build());
		// An event, because Minecraft does not ask the block if someone is sneaking with an item in the hand.
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			BlockState state = level.getBlockState(hit.getBlockPos());
			if (!player.isCreative() || !player.isSecondaryUseActive() || !(state.getBlock() instanceof ValvePipeBlock) || !level.mayInteract(player, hit.getBlockPos())) {
				return InteractionResult.PASS;
			}
			if (!level.isClientSide()) {
				ValvePipeBlock.turnValve(level, hit.getBlockPos(), state);
			}
			return InteractionResult.SUCCESS;
		});
	}

	private static void pipe(String name, PipeSize size, boolean white, PipeBlock.Factory<? extends PipeBlock> factory) {
		ResourceLocation id = IndustrialBlocks.id(name);
		BlockBehaviour.Properties properties = BlockBehaviour.Properties.of().mapColor(white ? MapColor.SNOW : MapColor.COLOR_BLACK).strength(1.5F, 6.0F).sound(SoundType.STONE).noOcclusion();
		PipeBlock pipe = Registry.register(BuiltInRegistries.BLOCK, id, factory.create(size, white, properties.setId(ResourceKey.create(Registries.BLOCK, id))));
		Registry.register(BuiltInRegistries.ITEM, id, new PipeItem(pipe, new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id)).useBlockDescriptionPrefix()));
		PIPES.add(pipe);
	}
}
