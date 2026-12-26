#!/usr/bin/env python3
"""Regenerates every asset of the mod from a GT5-Unofficial checkout.

    python3 tools/generate_assets.py /path/to/GT5-Unofficial

Needs Pillow and ffmpeg (with libvorbis). The table below is the only place that says which
machine a block copies; the ids must match SoundBlocks.IDS in the Java sources (checked here).
"""
import json
import re
import shutil
import subprocess
import sys
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from PIL import Image

import generate_lighting

MOD = "fxw-s-industrial-blocks"
ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
OUT = RES / "assets" / MOD
DATA = RES / "data"
JAVA_IDS = ROOT / "src/main/java/com/kirisamepure/fxwsindustrialblocks/SoundBlocks.java"

GT = "gregtech/textures/blocks/iconsets/"
PP = "miscutils/textures/blocks/iconsets/controllerFaces/"
TE = "miscutils/textures/blocks/TileEntities/"
GG = "goodgenerator/textures/blocks/"


def gt(name):
    """Standard GregTech overlay set: off, off glow, on, on glow."""
    return [GT + name + s for s in ("", "_GLOW", "_ACTIVE", "_ACTIVE_GLOW")]


def pp(name):
    """Standard GT++ overlay set."""
    return [PP + name + s for s in ("", "Glow", "Active", "ActiveGlow")]


def tt(name):
    """TecTech screens have no glow file, the lit screen itself glows."""
    return [GT + name, None, GT + name + "_ACTIVE", GT + name + "_ACTIVE"]


MATTER_FAB = [TE + "adv_machine_matterfab" + s for s in ("", "_glow", "_active", "_active_glow")]
PRECISE = [GT + s for s in ("OVERLAY_QCHEST", "OVERLAY_QCHEST_GLOW", "OVERLAY_QTANK", "OVERLAY_QTANK_GLOW")]
TURBINE = [GT + "LARGETURBINE_NEW5", None, GT + "LARGETURBINE_NEW_ACTIVE5", None]
STEEL = GT + "MACHINE_CASING_SOLID_STEEL"
STAINLESS = GT + "MACHINE_CASING_CLEAN_STAINLESSSTEEL"
BRONZE = GT + "MACHINE_BRONZEPLATEDBRICKS"

# id, English name, Chinese name, sound, casing (side or (side, top, bottom)), overlays
BLOCKS = [
    # Sounds shared by many machines, named after the machine they describe best.
    ("assembler", "Assembler", "组装机", "gtceu/assembler", GG + "preciseUnitCasing/0", PRECISE),
    ("arc_furnace", "Arc Furnace", "电弧炉", "gtceu/arc", STEEL, gt("OVERLAY_FRONT_DISTILLATION_TOWER")),
    ("chemical_bath", "Chemical Bath", "化学浸洗机", "gtceu/bath", (TE + "MACHINE_CASING_STABLE_GRISIUM", TE + "MACHINE_CASING_STABLE_GRISIUM_TOP", TE + "MACHINE_CASING_STABLE_GRISIUM_TOP"), pp("industrialWashPlant")),
    ("large_boiler", "Large Boiler", "大型锅炉", "gtceu/boiler", BRONZE, gt("OVERLAY_FRONT_LARGE_BOILER")),
    ("centrifuge", "Centrifuge", "离心机", "gtceu/centrifuge", TE + "MACHINE_CASING_CENTRIFUGE", TURBINE),
    ("chemical_reactor", "Chemical Reactor", "化学反应釜", "gtceu/chemical", GT + "MACHINE_CASING_CHEMICALLY_INERT", gt("OVERLAY_FRONT_LARGE_CHEMICAL_REACTOR")),
    ("compressor", "Compressor", "压缩机", "gtceu/compressor", GT + "COMPRESSOR_CASING", gt("OVERLAY_FRONT_MULTI_COMPRESSOR")),
    ("fluid_solidifier", "Fluid Solidifier", "流体固化器", "gtceu/cooling", GT + "MASS_SOLIDIFIER_CASING", gt("OVERLAY_FRONT_MASS_SOLIDIFIER")),
    ("cutting_machine", "Cutting Machine", "切割机", "gtceu/cut", GT + "CUTTING_FACTORY_FRAME", pp("industrialCuttingMachine")),
    ("electrolyzer", "Electrolyzer", "电解机", "gtceu/electrolyzer", TE + "MACHINE_CASING_STABLE_POTIN", pp("industrialElectrolyzer")),
    ("pyrolyse_oven", "Pyrolyse Oven", "热解炉", "gtceu/fire", GT + "MACHINE_ULV_SIDE", gt("OVERLAY_FRONT_PYROLYSE_OVEN")),
    ("forge_hammer", "Forge Hammer", "锻造锤", "gtceu/forge_hammer", GT + "FORGE_CASING", pp("industrialForgeHammer")),
    ("electric_furnace", "Electric Furnace", "电炉", "gtceu/furnace", GT + "MACHINE_HEATPROOFCASING", gt("OVERLAY_FRONT_MULTI_SMELTER")),
    ("microwave", "Microwave", "微波炉", "gtceu/hum", STAINLESS, gt("OVERLAY_FRONT_ELECTRIC_BLAST_FURNACE")),
    ("macerator", "Macerator", "研磨机", "gtceu/macerator", TE + "MACHINE_CASING_STABLE_TUMBAGA", MATTER_FAB),
    ("ore_drilling_plant", "Ore Drilling Plant", "采矿场", "gtceu/miner", GT + "MACHINE_CASING_STABLE_TITANIUM", gt("OVERLAY_FRONT_ORE_DRILL")),
    ("mixer", "Mixer", "搅拌机", "gtceu/mixer", GT + "MIXING_CASING", pp("industrialMixer")),
    ("wiremill", "Wiremill", "线材轧机", "gtceu/motor", TE + "MACHINE_CASING_STABLE_MARAGINGSTEEL", pp("industrialWiremill")),
    ("pump", "Pump", "泵", "gtceu/pump", STEEL, gt("OVERLAY_FRONT_OIL_DRILL")),
    ("replicator", "Replicator", "复制机", "gtceu/replicator", GT + "ELEMENTAL_CONFINEMENT_SHELL", pp("elementalDuplicator")),
    ("alloy_smelter", "Alloy Smelter", "合金炉", "ic2/InductionLoop", TE + "MACHINE_CASING_STABLE_ZIRCONIUM_CARBIDE", pp("alloyBlastSmelter")),
    ("electromagnetic_separator", "Electromagnetic Separator", "电磁选矿机", "ic2/MagnetizerLoop", GT + "MACHINE_CASING_EMS", gt("OVERLAY_FRONT_EMS")),
    ("extractor", "Extractor", "提取机", "ic2/ExtractorOp", STAINLESS, gt("OVERLAY_FRONT_INDUSTRIAL_EXTRACTOR")),
    ("printer", "Printer", "印刷机", "ic2/CompressorOp", GT + "STURDY_PRINTER_CASING", pp("industrialChisel")),
    ("recycler", "Recycler", "回收机", "ic2/RecyclerOp", GT + "MATTER_FABRICATOR_CASING", MATTER_FAB),
    # Multiblocks with a loop of their own.
    ("electric_blast_furnace", "Electric Blast Furnace", "电力高炉", "gregtech/MTEElectricBlastFurnace", GT + "MACHINE_HEATPROOFCASING", gt("OVERLAY_FRONT_ELECTRIC_BLAST_FURNACE")),
    ("vacuum_freezer", "Vacuum Freezer", "真空冷冻机", "gregtech/MTEVacuumFreezer", GT + "MACHINE_CASING_FROST_PROOF", gt("OVERLAY_FRONT_VACUUM_FREEZER")),
    ("distillation_tower", "Distillation Tower", "蒸馏塔", "gregtech/DistilleryLoop", STAINLESS, gt("OVERLAY_FRONT_DISTILLATION_TOWER")),
    ("oil_drilling_rig", "Oil Drilling Rig", "石油钻机", "gregtech/MTEOilDrillBase", STEEL, gt("OVERLAY_FRONT_OIL_DRILL")),
    ("large_turbine", "Large Turbine", "大型涡轮", "gregtech/MTELargeTurbine", GT + "MACHINE_CASING_TURBINE_STEEL", TURBINE),
    ("fusion_reactor", "Fusion Reactor", "聚变反应堆", "gregtech/FusionLoop", GT + "MACHINE_CASING_FUSION_GLASS", [GT + "OVERLAY_FUSION1", None, GT + "OVERLAY_FUSION1", GT + "OVERLAY_FUSION1_GLOW"]),
    ("precise_assembler", "Precise Auto-Assembler MT-3662", "精密自动组装机MT-3662", "gregtech/MTEPreciseAssembler", GG + "preciseUnitCasing/3", PRECISE),
    ("industrial_lathe", "Industrial Precision Lathe", "工业精密车床", "gregtech/MultiLatheLoop", STEEL, gt("OVERLAY_FRONT_MULTI_LATHE")),
    ("industrial_autoclave", "Industrial Autoclave", "工业高压釜", "gregtech/MultiAutoclaveLoop", GT + "MACHINE_CASING_AUTOCLAVE", gt("OVERLAY_FRONT_MULTI_AUTOCLAVE")),
    ("industrial_arc_furnace", "Industrial Arc Furnace", "工业电弧炉", "gregtech/MTEIndustrialArcFurnace", STEEL, gt("OVERLAY_FRONT_DISTILLATION_TOWER")),
    ("ore_washing_plant", "Ore Washing Plant", "洗矿厂", "gregtech/MTEIndustrialWashPlant", (TE + "MACHINE_CASING_STABLE_GRISIUM", TE + "MACHINE_CASING_STABLE_GRISIUM_TOP", TE + "MACHINE_CASING_STABLE_GRISIUM_TOP"), pp("industrialWashPlant")),
    ("industrial_cutting_factory", "Industrial Cutting Factory", "工业切割厂", "gregtech/MTEIndustrialCuttingMachine", GT + "CUTTING_FACTORY_FRAME", pp("industrialCuttingMachine")),
    ("large_thermal_refinery", "Large Thermal Refinery", "大型热力精炼厂", "gregtech/MTEIndustrialThermalCentrifuge", TE + "MACHINE_CASING_STABLE_RED_STEEL", pp("industrialThermalCentrifuge")),
    ("large_sifter", "Large Sifter", "大型筛选机", "gregtech/MTEIndustrialSifter", GT + "INDUSTRIAL_SIEVE_CASING", pp("industrialSifter")),
    ("algae_farm", "Algae Farm", "藻类农场", "gregtech/MTEAlgaePondBase", GT + "ALGAE_CASING", pp("algaePondBase")),
    ("cryogenic_freezer", "Cryogenic Freezer", "凛冰冷冻机", "gregtech/MTEIndustrialVacuumFreezer", TE + "MACHINE_CASING_ADVANCED_CRYOGENIC", pp("industrialVacuumFreezer")),
    ("volcanus", "Volcanus", "炽焱高炉", "gregtech/MTEAdvEBF", TE + "MACHINE_CASING_ADVANCED_VOLCANUS", pp("advancedEBF")),
    ("exothermic_hearth", "Exothermic Hearth", "放热炉膛", "gregtech/MTEExothermicHearth", tuple(GT + "MACHINE_CASING_HEARTH_" + s for s in ("SIDE", "TOP", "BOTTOM")), gt("OVERLAY_FRONT_HEARTH")),
    ("endothermic_fridge", "Endothermic Fridge", "吸热冰柜", "gregtech/MTEEndothermicFridge", tuple(GT + "MACHINE_CASING_FRIDGE_" + s for s in ("SIDE", "TOP", "BOTTOM")), gt("OVERLAY_FRONT_FRIDGE")),
    ("steam_washer", "Steam Washer", "蒸汽洗矿机", "gregtech/SteamWasherLoop", BRONZE, gt("OVERLAY_FRONT_STEAM_WASHER")),
    ("steam_centrifuge", "Steam Centrifuge", "蒸汽离心机", "gregtech/SteamCentrifugeLoop", BRONZE, gt("OVERLAY_FRONT_STEAM_CENTRIFUGE")),
    ("water_pump", "Water Pump", "水泵", "gregtech/WaterPumpLoop", GT + "PRIMITIVE_WOODEN_CASING_SIDE", gt("OVERLAY_FRONT_WATER_PUMP")),
    ("clarifier_purification_unit", "Clarifier Purification Unit", "澄清器净化单元", "gregtech/PurificationPlantLoop", GT + "WATER_PLANT_CONCRETE_CASING", gt("OVERLAY_FRONT_DISTILLATION_TOWER")),
    ("ozonation_purification_unit", "Ozonation Purification Unit", "臭氧净化单元", "gregtech/PurificationOzonationLoop", GT + "MACHINE_CASING_OZONE", gt("OVERLAY_FRONT_LARGE_CHEMICAL_REACTOR")),
    ("flocculation_purification_unit", "Flocculation Purification Unit", "絮凝净化单元", "gregtech/PurificationCoagulationLoop", GT + "MACHINE_CASING_FLOCCULATION", gt("OVERLAY_FRONT_LARGE_CHEMICAL_REACTOR")),
    ("ph_neutralization_purification_unit", "pH Neutralization Purification Unit", "pH中和净化单元", "gregtech/PurificationPhLoop", GT + "MACHINE_CASING_NAQUADAH_REINFORCED_WATER_PLANT", gt("OVERLAY_FRONT_LARGE_CHEMICAL_REACTOR")),
    ("plasma_heating_purification_unit", "Extreme Temperature Fluctuation Purification Unit", "极端温度波动净化单元", "gregtech/PurificationPlasmaLoop", GT + "MACHINE_CASING_PLASMA_HEATER", gt("OVERLAY_FRONT_LARGE_CHEMICAL_REACTOR")),
    ("black_hole_compressor", "Pseudostable Black Hole Containment Field", "伪稳态黑洞约束场", "gregtech/BlackHoleCompressorLoop", GT + "EXTREME_DENSITY_CASING", gt("OVERLAY_MULTI_BLACKHOLE")),
    ("extreme_entity_crusher", "Extreme Entity Crusher", "极限实体粉碎机", "gregtech/MTEExtremeEntityCrusher", STEEL, gt("OVERLAY_FRONT_DISTILLATION_TOWER")),
    ("mega_apiary", "Industrial Apicultural Acclimatiser and Drone Domestication Station", "工业蜂群驯化站", "gregtech/MTEMegaIndustrialApiary", BRONZE, gt("OVERLAY_FRONT_DISTILLATION_TOWER")),
    ("spinmatron", "Spinmatron-2737", "Spinmatron-2737 离心机", "gregtech/MTESpinmatron", GT + "SPINMATRON_CASING", gt("TFFT")),
    ("exo_foundry", "Exo-Foundry", "星外铸造厂", "gregtech/MTEExoFoundry", GT + "EXOFOUNDRY_CASING", gt("OVERLAY_FRONT_EXOFOUNDRY")),
    ("nanochip_assembly_complex", "Nanochip Assembly Complex", "纳米芯片组装复合体", "gregtech/MTENanochipAssemblyComplex", GT + "NANOCHIP_MESH_INTERFACE_CASING", gt("OVERLAY_FRONT_NANOCHIP_ASSEMBLY_COMPLEX")),
    ("quantum_force_transformer", "Quantum Force Transformer", "量子操纵者", "gregtech/MTEQuantumForceTransformer", "QFT_CASING", pp("quantumForceTransformer")),
    ("bec_generator", "Bose-Einstein Condensate Generator", "玻色-爱因斯坦凝聚态发生器", "gregtech/MTEBECGenerator", GT + "BEC_CASING", [GT + "BEC_CONTROLLER_BACKGROUND", None, GT + "BEC_CONTROLLER_BACKGROUND", GT + "BEC_GENERATOR_ACTIVE"]),
    ("dimensionally_transcendent_plasma_forge", "Dimensionally Transcendent Plasma Forge", "超维度等离子锻炉", "gregtech/PlasmaForgeLoop", GT + "MACHINE_DIM_BRIDGE", [GT + "OVERLAY_DTPF_OFF", GT + "OVERLAY_DTPF_OFF_GLOW", GT + "OVERLAY_DTPF_ON", GT + "OVERLAY_FUSION1_GLOW"]),
    ("eye_of_harmony", "Eye of Harmony", "鸿蒙之眼", "gregtech/MTEEyeOfHarmony", GT + "EM_ULTIMATE_CASING", tt("EM_BHG")),
    ("forge_of_the_gods", "Forge of the Gods", "诸神之锻炉", "gregtech/MTEForgeOfGods", "GODFORGE_CASING", [GT + "GODFORGE_CONTROLLER", None, GT + "GODFORGE_CONTROLLER", GT + "GODFORGE_CONTROLLER_GLOW"]),
    ("research_station", "Research Station", "研究站", "tectech/fx_lo_freq", (GT + "EM_PC_ADV", GT + "EM_PC_ADV_NONSIDE", GT + "EM_PC_ADV_NONSIDE"), tt("EM_CONTROLLER")),
    ("quantum_computer", "Quantum Computer", "量子计算机", "tectech/fx_hi_freq", (GT + "EM_PC_ADV", GT + "EM_PC_ADV_NONSIDE", GT + "EM_PC_ADV_NONSIDE"), tt("EM_COMPUTER")),
    ("active_transformer", "Active Transformer", "有源变压器", "tectech/fx_noise", GT + "EM_POWER", tt("EM_CONTROLLER")),
    ("space_elevator", "Space Elevator", "太空电梯", "tectech/fx_whooum", "gtnhintergalactic/textures/blocks/spaceElevator/BaseCasing", tt("EM_CONTROLLER")),
]

# Decibels. The original of this one is so quiet (-64 dB on average) that it cannot be heard in the game.
GAIN = {"quantum_computer": 30}


def dump(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


class Assets:
    def __init__(self, gt_root):
        self.src = Path(gt_root) / "src/main/resources/assets"

    def png(self, ref):
        return self.src / (ref + ".png")

    def frame(self, ref):
        img = Image.open(self.png(ref)).convert("RGBA")
        return img.crop((0, 0, img.width, img.width))

    def copy(self, ref, name):
        dst = OUT / "textures/block" / (name + ".png")
        img = Image.open(self.png(ref)).convert("RGBA")
        self.save(img, ref, dst)

    def save(self, img, ref, dst):
        dst.parent.mkdir(parents=True, exist_ok=True)
        img.save(dst, optimize=True)
        meta = Path(str(self.png(ref)) + ".mcmeta")
        if meta.exists():
            anim = json.loads(meta.read_text(encoding="utf-8"))["animation"]
            count = img.height // img.width
            for f in anim.get("frames", []):
                index = f["index"] if isinstance(f, dict) else f
                assert index < count, f"{ref}: frame {index} of {count}"
            dump(Path(str(dst) + ".mcmeta"), {"animation": anim})
        else:
            assert img.width == img.height, f"{ref}: {img.size} without mcmeta"

    def overlay(self, ref, casing_ref, name, below=None):
        """Copies an overlay. The block uses the cutout layer, which has no blending, so
        half-transparent pixels are blended with what is underneath them here."""
        img = Image.open(self.png(ref)).convert("RGBA")
        base = self.frame(casing_ref)
        if below:
            top = self.frame(below)
            size = max(base.width, top.width)
            base = base.resize((size, size), Image.NEAREST)
            base.alpha_composite(top.resize((size, size), Image.NEAREST))
        size = max(base.width, img.width)
        base = base.resize((size, size), Image.NEAREST)
        img = img.resize((size, img.height * size // img.width), Image.NEAREST)
        for top in range(0, img.height, size):
            frame = img.crop((0, top, size, top + size))
            blended = base.copy()
            blended.alpha_composite(frame)
            solid = frame.getchannel("A").point(lambda a: 255 if a >= 26 else 0)
            blended.putalpha(solid)
            img.paste(blended, (0, top))
        if img.getchannel("A").getbbox() is None:
            return None
        self.save(img, ref, OUT / "textures/block" / (name + ".png"))
        return f"{MOD}:block/{name}"


def model(textures, has_glow):
    everything = [0, 0, 0], [16, 16, 16]
    sides = {"north": "#side", "east": "#side", "south": "#side", "west": "#side", "up": "#top", "down": "#bottom"}
    elements = [{"from": everything[0], "to": everything[1],
                 "faces": {d: {"texture": t, "cullface": d} for d, t in sides.items()}}]
    if "front" in textures:
        elements.append({"from": everything[0], "to": everything[1],
                         "faces": {"north": {"texture": "#front", "cullface": "north"}}})
    if has_glow:
        elements.append({"from": everything[0], "to": everything[1], "shade": False, "light_emission": 15,
                         "faces": {"north": {"texture": "#glow", "cullface": "north"}}})
    return {"parent": "minecraft:block/block", "textures": textures, "elements": elements}


def convert_sound(job):
    src, dst = job
    dst.parent.mkdir(parents=True, exist_ok=True)
    rate = int(subprocess.check_output(["ffprobe", "-v", "error", "-select_streams", "a:0", "-show_entries", "stream=sample_rate",
                                        "-of", "csv=p=0", str(src)], text=True).strip().strip(","))
    # Mono is required: OpenAL neither positions nor attenuates stereo buffers, and Sound Physics
    # can only filter the reverb sends of a positioned source.
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(src), "-map", "0:a:0", "-map_metadata", "-1", "-vn",
                    "-af", f"volume={GAIN.get(dst.stem, 0)}dB", "-ac", "1", "-ar", str(min(rate, 48000)), "-c:a", "libvorbis", "-q:a", "5", "-fflags", "+bitexact",
                    "-flags:a", "+bitexact", str(dst)], check=True)


def main():
    assets = Assets(sys.argv[1])
    ids = [b[0] for b in BLOCKS]
    assert len(set(ids)) == len(ids) and len({b[3] for b in BLOCKS}) == len(BLOCKS), "duplicate id or sound"
    java = re.search(r"IDS = List\.of\((.*?)\);", JAVA_IDS.read_text(encoding="utf-8"), re.S).group(1)
    assert re.findall(r'"(\w+)"', java) == ids, "SoundBlocks.IDS differs from BLOCKS"

    for sub in ("textures/block", "sounds", "blockstates", "models", "items"):
        shutil.rmtree(OUT / sub, ignore_errors=True)
    shutil.rmtree(DATA, ignore_errors=True)

    en = json.loads((ROOT / "tools/lang/en_us.json").read_text(encoding="utf-8"))
    zh = json.loads((ROOT / "tools/lang/zh_cn.json").read_text(encoding="utf-8"))
    sounds, jobs, casings = {}, [], {}

    def casing(ref):
        if ref not in casings:
            name = "casing/" + re.sub(r"\W+", "_", ref.split("/blocks/")[1].split("/", 1)[-1]).lower()
            if ref.startswith(GG):
                name = "casing/precise_unit_casing_" + ref[-1]
            assert name not in {n for n in casings.values()}, name
            assets.copy(ref, name)
            casings[ref] = name
        return f"{MOD}:block/{casings[ref]}"

    for id_, name_en, name_zh, sound, casing_ref, overlays in BLOCKS:
        casing_ref = {"QFT_CASING": QFT_CASING, "GODFORGE_CASING": GODFORGE_CASING}.get(casing_ref, casing_ref)
        side, top, bottom = casing_ref if isinstance(casing_ref, tuple) else (casing_ref,) * 3
        block = id_ + "_sound_block"
        for state, face, glow in (("", overlays[0], overlays[1]), ("_active", overlays[2], overlays[3])):
            textures = {"side": casing(side), "top": casing(top), "bottom": casing(bottom), "particle": casing(side)}
            assert assets.png(face).exists(), face
            front = assets.overlay(face, side, f"{id_}/front{state}")
            if front:
                textures["front"] = front
            lit = None
            if glow and assets.png(glow).exists():
                lit = assets.overlay(glow, side, f"{id_}/glow{state}", below=face)
            if lit:
                textures["glow"] = lit
            elif glow:
                print("no glow:", id_, glow)
            dump(OUT / "models/block" / (block + state + ".json"), model(textures, lit is not None))
        variants = {}
        for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
            for active in ("false", "true"):
                variant = {"model": f"{MOD}:block/{block}{'_active' if active == 'true' else ''}"}
                if y:
                    variant["y"] = y
                variants[f"active={active},facing={facing}"] = variant
        dump(OUT / "blockstates" / (block + ".json"), {"variants": variants})
        dump(OUT / "items" / (block + ".json"), {"model": {"type": "minecraft:model", "model": f"{MOD}:block/{block}_active"}})
        dump(DATA / MOD / "loot_table/blocks" / (block + ".json"), {
            "type": "minecraft:block",
            "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{MOD}:{block}"}],
                       "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
        en[f"block.{MOD}.{block}"] = name_en + " Sound Block"
        zh[f"block.{MOD}.{block}"] = name_zh + "声音方块"
        en[f"subtitles.{MOD}.{id_}"] = name_en + " runs"
        zh[f"subtitles.{MOD}.{id_}"] = name_zh + "：运转"
        namespace, file = sound.split("/")
        jobs.append((assets.src / namespace / "sounds" / (file + ".ogg"), OUT / "sounds/loop" / (id_ + ".ogg")))
        sounds["loop." + id_] = {"subtitle": f"subtitles.{MOD}.{id_}", "sounds": [f"{MOD}:loop/{id_}"]}

    dump(OUT / "sounds.json", sounds)
    dump(OUT / "lang/en_us.json", en)
    dump(OUT / "lang/zh_cn.json", zh)
    dump(DATA / "minecraft/tags/block/mineable/pickaxe.json", {
        "values": [f"{MOD}:{i}_sound_block" for i in ids] + [f"{MOD}:{i}" for i in generate_lighting.BLOCKS]})
    shutil.rmtree(OUT / "textures/entity", ignore_errors=True)
    generate_lighting.generate(OUT, DATA)
    with ThreadPoolExecutor() as pool:
        list(pool.map(convert_sound, jobs))
    assets.frame(GT + "MACHINE_HEATPROOFCASING").resize((128, 128), Image.NEAREST).save(OUT / "icon.png")
    icon = Image.open(OUT / "icon.png")
    for name in ("front_active", "glow_active"):
        icon.alpha_composite(Image.open(OUT / f"textures/block/electric_blast_furnace/{name}.png").convert("RGBA").resize((128, 128), Image.NEAREST))
    icon.save(OUT / "icon.png", optimize=True)
    print(len(BLOCKS), "blocks")


QFT_CASING = TE + "machine_top"
GODFORGE_CASING = GT + "GODFORGE_INNER"

if __name__ == "__main__":
    main()
