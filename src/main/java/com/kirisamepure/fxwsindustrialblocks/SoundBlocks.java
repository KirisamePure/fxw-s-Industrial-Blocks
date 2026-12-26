package com.kirisamepure.fxwsindustrialblocks;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

public final class SoundBlocks {
	/** One block per machine loop. tools/generate_assets.py holds the matching sound and textures. */
	public static final List<String> IDS = List.of(
		"assembler",
		"arc_furnace",
		"chemical_bath",
		"large_boiler",
		"centrifuge",
		"chemical_reactor",
		"compressor",
		"fluid_solidifier",
		"cutting_machine",
		"electrolyzer",
		"pyrolyse_oven",
		"forge_hammer",
		"electric_furnace",
		"microwave",
		"macerator",
		"ore_drilling_plant",
		"mixer",
		"wiremill",
		"pump",
		"replicator",
		"alloy_smelter",
		"electromagnetic_separator",
		"extractor",
		"printer",
		"recycler",
		"electric_blast_furnace",
		"vacuum_freezer",
		"distillation_tower",
		"oil_drilling_rig",
		"large_turbine",
		"fusion_reactor",
		"precise_assembler",
		"industrial_lathe",
		"industrial_autoclave",
		"industrial_arc_furnace",
		"ore_washing_plant",
		"industrial_cutting_factory",
		"large_thermal_refinery",
		"large_sifter",
		"algae_farm",
		"cryogenic_freezer",
		"volcanus",
		"exothermic_hearth",
		"endothermic_fridge",
		"steam_washer",
		"steam_centrifuge",
		"water_pump",
		"clarifier_purification_unit",
		"ozonation_purification_unit",
		"flocculation_purification_unit",
		"ph_neutralization_purification_unit",
		"plasma_heating_purification_unit",
		"black_hole_compressor",
		"extreme_entity_crusher",
		"mega_apiary",
		"spinmatron",
		"exo_foundry",
		"nanochip_assembly_complex",
		"quantum_force_transformer",
		"bec_generator",
		"dimensionally_transcendent_plasma_forge",
		"eye_of_harmony",
		"forge_of_the_gods",
		"research_station",
		"quantum_computer",
		"active_transformer",
		"space_elevator");

	private static final List<SoundBlock> BLOCKS = new ArrayList<>();
	private static BlockEntityType<SoundBlockEntity> blockEntityType;

	private SoundBlocks() {
	}

	public static List<SoundBlock> blocks() {
		return BLOCKS;
	}

	public static BlockEntityType<SoundBlockEntity> blockEntityType() {
		return blockEntityType;
	}

	static void register() {
		for (String id : IDS) {
			BLOCKS.add(registerBlock(id));
		}

		blockEntityType = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, IndustrialBlocks.id("sound_block"),
				FabricBlockEntityTypeBuilder.create(SoundBlockEntity::new, BLOCKS.toArray(Block[]::new)).build());

		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, IndustrialBlocks.id("sound_blocks"), FabricItemGroup.builder()
				.title(Component.translatable("itemGroup." + IndustrialBlocks.MOD_ID + ".sound"))
				.icon(() -> new ItemStack(BLOCKS.getFirst()))
				.displayItems((parameters, output) -> BLOCKS.forEach(output::accept))
				.build());
	}

	private static SoundBlock registerBlock(String id) {
		// Registered (not just played by name) so that Sound Physics Remastered lists it in its sound rate config.
		ResourceLocation soundId = IndustrialBlocks.id("loop." + id);
		SoundEvent loop = Registry.register(BuiltInRegistries.SOUND_EVENT, soundId, SoundEvent.createVariableRangeEvent(soundId));

		ResourceLocation blockId = IndustrialBlocks.id(id + "_sound_block");
		SoundBlock block = Registry.register(BuiltInRegistries.BLOCK, blockId, new SoundBlock(loop, BlockBehaviour.Properties.of()
				.setId(ResourceKey.create(Registries.BLOCK, blockId))
				.mapColor(MapColor.METAL)
				.strength(3.0F, 6.0F)
				.sound(SoundType.METAL)));
		Registry.register(BuiltInRegistries.ITEM, blockId, new BlockItem(block, new Item.Properties()
				.setId(ResourceKey.create(Registries.ITEM, blockId))
				.useBlockDescriptionPrefix()));
		return block;
	}
}
