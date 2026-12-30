package com.kirisamepure.fxwsindustrialblocks.lighting;

import java.util.List;
import java.util.function.Function;

import com.kirisamepure.fxwsindustrialblocks.IndustrialBlocks;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

public final class LightingBlocks {
	public static final SodiumLampBlock SODIUM_LAMP = register("high_pressure_sodium_lamp", SodiumLampBlock::new, metal().lightLevel(state -> 7));
	public static final StreetLightBlock STREET_LIGHT = register("street_light", StreetLightBlock::new, metal().lightLevel(state -> 9));
	public static final LampPoleBlock LAMP_POLE = register("lamp_pole", LampPoleBlock::new, metal());
	public static final LighthouseBlock LIGHTHOUSE = register("lighthouse_lamp", LighthouseBlock::new, metal().lightLevel(state -> state.getValue(LighthouseBlock.ON) ? 15 : 0));
	public static final LedTubeBlock LED_TUBE = register("led_tube_light", LedTubeBlock::new, metal().lightLevel(LedTubeBlock::light));
	public static final LedTubeBlock RUSTED_LED_TUBE = register("rusted_led_tube_light", LedTubeBlock::new, metal().lightLevel(LedTubeBlock::light));
	public static final PanelLightBlock PANEL_LIGHT = register("panel_light", PanelLightBlock::new, metal().lightLevel(LedTubeBlock::light));
	public static final ConduitBlock CONDUIT = register("conduit", ConduitBlock::new, metal().strength(1.0F, 6.0F));
	public static final HangingRodBlock HANGING_ROD = register("hanging_rod", HangingRodBlock::new, metal().strength(1.0F, 6.0F));
	public static final SwitchBlock LIGHT_SWITCH = register("light_switch", SwitchBlock::new, metal().strength(1.0F, 6.0F));
	public static final WarningLightBlock WARNING_LIGHT = register("rotating_warning_light", WarningLightBlock::new, metal());
	public static final ExplosionProofLightBlock EXPLOSION_PROOF_LIGHT = register("explosion_proof_light", ExplosionProofLightBlock::new,
			metal().strength(2.0F, 1200.0F).lightLevel(state -> state.getValue(ExplosionProofLightBlock.BRIGHTNESS)));
	public static final ObstructionLightBlock OBSTRUCTION_LIGHT = register("obstruction_light", ObstructionLightBlock::new, metal());
	public static final SearchlightBlock SEARCHLIGHT = register("searchlight", SearchlightBlock::new, metal().lightLevel(state -> state.getValue(SearchlightBlock.ON) ? 7 : 0));
	public static final ExhaustVentBlock EXHAUST_VENT = register("exhaust_vent", ExhaustVentBlock::new, metal());
	public static final BollardLightBlock BOLLARD_LIGHT = register("bollard_light", BollardLightBlock::new, metal().lightLevel(state -> state.getValue(BollardLightBlock.BRIGHTNESS)));
	public static final ColumnLightBlock COLUMN_LIGHT = register("column_light", ColumnLightBlock::new, metal().lightLevel(state -> state.getValue(ColumnLightBlock.BRIGHTNESS)));
	public static final ColumnBaseBlock COLUMN_BASE = register("column_light_base", ColumnBaseBlock::new, metal());
	/** Has no item: only placed by lamps. */
	public static final LampLightBlock LAMP_LIGHT = registerBlock("lamp_light", LampLightBlock::new, BlockBehaviour.Properties.of()
			.replaceable().noCollision().noOcclusion().noLootTable().strength(-1.0F, 3600000.8F).randomTicks()
			.pushReaction(PushReaction.DESTROY).lightLevel(state -> state.getValue(LampLightBlock.LEVEL)));

	public static final BlockEntityType<LampBlockEntity> LAMP_BLOCK_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
			IndustrialBlocks.id("lamp"), FabricBlockEntityTypeBuilder.create(LampBlockEntity::new, SODIUM_LAMP, STREET_LIGHT, LIGHTHOUSE, LED_TUBE, RUSTED_LED_TUBE, PANEL_LIGHT,
					WARNING_LIGHT, EXPLOSION_PROOF_LIGHT, OBSTRUCTION_LIGHT, SEARCHLIGHT, EXHAUST_VENT, BOLLARD_LIGHT, COLUMN_LIGHT).build());

	public static final BlockEntityType<SwitchBlockEntity> SWITCH_BLOCK_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
			IndustrialBlocks.id("light_switch"), FabricBlockEntityTypeBuilder.create(SwitchBlockEntity::new, LIGHT_SWITCH).build());

	private LightingBlocks() {
	}

	public static void register() {
		LightingItems.register();
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, IndustrialBlocks.id("lighting"), FabricItemGroup.builder()
				.title(Component.translatable("itemGroup." + IndustrialBlocks.MOD_ID + ".lighting"))
				.icon(() -> new ItemStack(SODIUM_LAMP))
				.displayItems((parameters, output) -> List.<ItemLike>of(SODIUM_LAMP, STREET_LIGHT, LAMP_POLE, LIGHTHOUSE, LED_TUBE, RUSTED_LED_TUBE, PANEL_LIGHT, CONDUIT, HANGING_ROD, LIGHT_SWITCH,
						WARNING_LIGHT, EXPLOSION_PROOF_LIGHT, OBSTRUCTION_LIGHT, SEARCHLIGHT, EXHAUST_VENT, BOLLARD_LIGHT, COLUMN_LIGHT, COLUMN_BASE, LightingItems.FLASHLIGHT, LightingItems.STRONG_FLASHLIGHT).forEach(output::accept))
				.build());
		LampLights.register();
		LampNetworking.register();
		Lighthouses.register();
		ClearBlocks.register();
		Circuits.register();
	}

	private static BlockBehaviour.Properties metal() {
		return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0F, 6.0F).sound(SoundType.METAL).noOcclusion();
	}

	private static <T extends Block> T register(String name, Function<BlockBehaviour.Properties, T> factory, BlockBehaviour.Properties properties) {
		T block = registerBlock(name, factory, properties);
		ResourceLocation id = IndustrialBlocks.id(name);
		Item.Properties item = new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id)).useBlockDescriptionPrefix();
		Registry.register(BuiltInRegistries.ITEM, id, block instanceof LedTubeBlock || block instanceof ConduitBlock || block instanceof HangingRodBlock || block instanceof SwitchBlock ? new RowItem(block, item) : new BlockItem(block, item));
		return block;
	}

	private static <T extends Block> T registerBlock(String name, Function<BlockBehaviour.Properties, T> factory, BlockBehaviour.Properties properties) {
		ResourceLocation id = IndustrialBlocks.id(name);
		return Registry.register(BuiltInRegistries.BLOCK, id, factory.apply(properties.setId(ResourceKey.create(Registries.BLOCK, id))));
	}
}
