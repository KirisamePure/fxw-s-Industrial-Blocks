"""Textures and models of the lighting blocks, all original. Called by generate_assets.py.

On its own (adds to what is already generated): python3 tools/generate_lighting.py
"""
import json
import random
from pathlib import Path

from PIL import Image, ImageDraw

MOD = "fxw-s-industrial-blocks"
BLOCKS = ["high_pressure_sodium_lamp", "street_light", "lamp_pole"]
ROTATION = {"north": 0, "east": 90, "south": 180, "west": 270}
YELLOW, WHITE = ((255, 226, 140), (255, 176, 64)), ((255, 255, 255), (205, 226, 246))


def dump(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def metal(size, base, seed, light=14):
    """Painted metal: vertical shading, a little noise and a few rust specks."""
    rng = random.Random(seed)
    img = Image.new("RGBA", size)
    for y in range(size[1]):
        for x in range(size[0]):
            shade = light * (1 - 2 * y / (size[1] - 1)) + rng.choice((-6, -3, 0, 0, 3, 6))
            color = [base[0] + shade, base[1] + shade, base[2] + shade]
            if rng.random() < 0.025:
                color = [color[0] + 18, color[1] - 4, color[2] - 18]
            img.putpixel((x, y), tuple(int(max(0, min(255, c))) for c in color) + (255,))
    return img


def lens(size, colors):
    """Bright in the middle, with the fine lines of a prismatic glass."""
    img = Image.new("RGBA", (size, size))
    for y in range(size):
        for x in range(size):
            d = min(1, (((x + .5) / size * 2 - 1) ** 2 + ((y + .5) / size * 2 - 1) ** 2) ** .5)
            line = -14 if x % 4 == 0 else 0
            img.putpixel((x, y), tuple(int(max(0, a + (b - a) * d + line)) for a, b in zip(*colors)) + (255,))
    return img


def box(frm, to, texture, faces="down up north south west east", **extra):
    return {"from": frm, "to": to, **extra, "faces": {f: {"texture": texture} for f in faces.split()}}


def generate(out, data):
    def texture(name, img):
        path = out / "textures" / (name + ".png")
        path.parent.mkdir(parents=True, exist_ok=True)
        img.save(path, optimize=True)

    def model(name, textures, elements, **extra):
        dump(out / f"models/block/{name}.json", {"parent": "minecraft:block/block", "ambientocclusion": False, **extra,
             "textures": {k: f"{MOD}:block/lighting/{v}" for k, v in textures.items()}, "elements": elements})

    texture("block/lighting/lamp_metal", metal((16, 16), (92, 96, 98), 1))
    texture("block/lighting/lamp_pole", metal((16, 16), (128, 132, 134), 2, light=0))
    texture("block/lighting/lens_yellow", lens(16, YELLOW))
    texture("block/lighting/lens_white", lens(16, WHITE))
    head = Image.new("RGBA", (64, 64))
    shell = metal((32, 32), (104, 108, 110), 3)
    draw = ImageDraw.Draw(shell)
    for x in range(0, 32, 8):
        draw.line((x, 0, x, 31), fill=(82, 86, 88, 255))
    head.paste(shell, (0, 0))
    head.paste(metal((32, 16), (62, 65, 67), 4), (0, 32))
    head.paste(metal((32, 16), (78, 82, 84), 5), (0, 48))
    head.paste(metal((32, 16), (196, 198, 200), 6), (32, 0))
    head.paste(lens(24, YELLOW).resize((32, 24)), (32, 16))
    head.paste(lens(24, WHITE).resize((32, 24)), (32, 40))
    texture("entity/sodium_lamp", head)

    metal_only = {"metal": "lamp_metal", "particle": "lamp_metal"}
    pole_only = {"pole": "lamp_pole", "particle": "lamp_pole"}
    lamp, pole = f"{MOD}:block/high_pressure_sodium_lamp", f"{MOD}:block/lamp_pole"

    # Sodium lamp, facing north. The head is drawn by the block entity renderer, the item has a simple one.
    hub = [box([5, 5, 5], [11, 11, 11], "#metal"), box([7, 7, 0], [9, 9, 5], "#metal")]
    model("high_pressure_sodium_lamp_hub", metal_only, hub)
    model("lamp_arm", pole_only, [box([6, 6, 0], [10, 10, 6], "#pole", "down up north west east")])
    model("lamp_arm_up", pole_only, [box([6, 10, 6], [10, 16, 10], "#pole", "up north south west east")])
    model("lamp_arm_down", pole_only, [box([6, 0, 6], [10, 6, 10], "#pole", "down north south west east")])
    item = [box([5, 5, 12], [11, 11, 16], "#metal"), box([7, 7, 10], [9, 9, 12], "#metal"), box([5, 5, 7], [11, 11, 10], "#metal"),
            box([4, 4, 5], [12, 12, 7], "#metal"), box([3, 3, 3], [13, 13, 5], "#metal"), box([2, 2, 1], [14, 14, 3], "#metal"),
            box([3, 3, 0.9], [13, 13, 1], "#lens", "north", light_emission=15, shade=False)]
    model("high_pressure_sodium_lamp_item", {**metal_only, "lens": "lens_yellow"}, item, display={
        "gui": {"rotation": [20, 145, 0], "scale": [0.8, 0.8, 0.8]}})
    arms = []
    for side, y in ROTATION.items():
        arms.append({"when": {side: "true"}, "apply": {"model": f"{MOD}:block/lamp_arm", "y": y, "uvlock": True}})
    vertical = [{"when": {side: "true"}, "apply": {"model": f"{MOD}:block/lamp_arm_{side}"}} for side in ("up", "down")]
    dump(out / "blockstates/high_pressure_sodium_lamp.json", {"multipart": [
        {"when": {"facing": side}, "apply": {"model": lamp + "_hub", "y": y}} for side, y in ROTATION.items()] + arms + vertical})

    # Lamp pole
    model("lamp_pole", pole_only, [box([6, 0, 6], [10, 16, 10], "#pole")])
    base = [box([2, 0, 2], [14, 2, 14], "#pole"), box([4, 2, 4], [12, 3, 12], "#pole"), box([5, 3, 5], [11, 5, 11], "#pole")]
    bolts = [box([x, 2, z], [x + 1, 3, z + 1], "#metal") for x in (2.75, 12.25) for z in (2.75, 12.25)]
    model("lamp_pole_base", {**pole_only, "metal": "lamp_metal"}, base + bolts)
    model("lamp_pole_cap", pole_only, [box([5.5, 15, 5.5], [10.5, 16, 10.5], "#pole")])
    model("lamp_pole_item", {**pole_only, "metal": "lamp_metal"}, [box([6, 0, 6], [10, 16, 10], "#pole")] + base + bolts)
    dump(out / "blockstates/lamp_pole.json", {"multipart": [
        {"apply": {"model": pole}}, {"when": {"base": "true"}, "apply": {"model": pole + "_base"}},
        {"when": {"cap": "true"}, "apply": {"model": pole + "_cap"}}] + arms})

    # Street light, facing north with the wall behind it
    variants = {}
    for color in ("yellow", "white"):
        model(f"street_light_{color}", {**metal_only, "lens": f"lens_{color}"}, [
            box([4, 10, 15], [12, 15, 16], "#metal"),
            box([4.5, 14, 11], [11.5, 14.5, 15], "#metal"),
            box([4.5, 11, 11], [5, 14, 15], "#metal"), box([11, 11, 11], [11.5, 14, 15], "#metal"),
            box([5, 12.5, 11], [11, 14, 11.5], "#metal"),
            box([5, 11.2, 11.3], [11, 14, 15], "#lens", "down north", light_emission=15, shade=False)],
            display={"gui": {"rotation": [10, 150, 0], "translation": [0, -3, 0], "scale": [1.3, 1.3, 1.3]}})
        for side, y in ROTATION.items():
            variants[f"color={color},facing={side}"] = {"model": f"{MOD}:block/street_light_{color}", "y": y}
    dump(out / "blockstates/street_light.json", {"variants": variants})

    # Invisible, only needs a particle texture
    dump(out / "models/block/lamp_light.json", {"textures": {"particle": f"{MOD}:block/lighting/lens_yellow"}})
    dump(out / "blockstates/lamp_light.json", {"variants": {"": {"model": f"{MOD}:block/lamp_light"}}})

    for block, item_model in zip(BLOCKS, ("high_pressure_sodium_lamp_item", "street_light_yellow", "lamp_pole_item")):
        dump(out / f"items/{block}.json", {"model": {"type": "minecraft:model", "model": f"{MOD}:block/{item_model}"}})
        dump(data / MOD / f"loot_table/blocks/{block}.json", {
            "type": "minecraft:block",
            "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{MOD}:{block}"}],
                       "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    # Trees may grow through the light of a lamp
    dump(data / "minecraft/tags/block/replaceable_by_trees.json", {"values": [f"{MOD}:lamp_light"]})


if __name__ == "__main__":
    resources = Path(__file__).resolve().parent.parent / "src/main/resources"
    generate(resources / f"assets/{MOD}", resources / "data")
