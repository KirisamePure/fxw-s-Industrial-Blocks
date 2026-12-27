"""Textures and models of the lighting blocks, all original. Called by generate_assets.py.

On its own (adds to what is already generated): python3 tools/generate_lighting.py
"""
import json
import random
from pathlib import Path

from PIL import Image, ImageDraw

MOD = "fxw-s-industrial-blocks"
BLOCKS = ["high_pressure_sodium_lamp", "street_light", "lamp_pole", "lighthouse_lamp", "led_tube_light", "rusted_led_tube_light"]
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


def rust(img, seed, amount):
    """Rust spots that run downwards."""
    rng = random.Random(seed)
    img = img.copy()
    for _ in range(amount):
        x, y, run = rng.randrange(img.width), rng.randrange(img.height), rng.randrange(1, 5)
        for i in range(run):
            for dx in range(2 if i == 0 else 1):
                at = ((x + dx) % img.width, (y + i) % img.height)
                old, color = img.getpixel(at), rng.choice(((122, 66, 34), (146, 82, 40), (98, 54, 32)))
                keep = 0.15 + 0.15 * i
                img.putpixel(at, tuple(int(c * (1 - keep) + o * keep) for c, o in zip(color, old)) + (255,))
    return img


def tube(center, edge):
    """Diffuser of an LED tube, brightest along the middle of each side."""
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        d = abs((y + .5) / 16 * 2 - 1) ** 2
        for x in range(16):
            img.putpixel((x, y), tuple(int(a + (b - a) * d) for a, b in zip(center, edge)) + (255,))
    return img


def lighthouse_side(size, glass, frame):
    """A Fresnel lens (or a metal panel) in a frame."""
    img = metal((size, size), frame, 7, light=8)
    if glass:
        for y in range(3, size - 3):
            for x in range(3, size - 3):
                d = min(1, (((x + .5) / size * 2 - 1) ** 2 + ((y + .5) / size * 2 - 1) ** 2) ** .5)
                ring = -26 if int(d * 9) % 2 else 0
                img.putpixel((x, y), tuple(int(max(0, a + (b - a) * d + ring)) for a, b in zip(*glass)) + (255,))
    else:
        draw = ImageDraw.Draw(img)
        draw.rectangle((3, 3, size - 4, size - 4), outline=tuple(c - 26 for c in frame) + (255,))
        for y in range(8, size - 7, 4):
            draw.line((7, y, size - 8, y), fill=tuple(c - 34 for c in frame) + (255,))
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
    texture("block/lighting/sodium_lamp", head)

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

    # Lighthouse lamp: foot and cap, the body between them turns and is drawn by the block entity renderer
    side = Image.new("RGBA", (64, 64))
    side.paste(lighthouse_side(32, None, (112, 118, 122)), (0, 0))
    side.paste(lighthouse_side(32, ((255, 255, 255), (206, 226, 248)), (112, 118, 122)), (32, 0))
    side.paste(lighthouse_side(32, ((120, 136, 144), (74, 88, 98)), (112, 118, 122)), (0, 32))
    texture("entity/lighthouse_lamp", side)
    texture("block/lighting/lighthouse_lens", side.crop((32, 0, 64, 32)))
    foot = [box([3, 0, 3], [13, 1.5, 13], "#metal"), box([4, 1.5, 4], [12, 2.5, 12], "#pole")]
    cap = [box([5, 15, 5], [11, 15.5, 11], "#metal"), box([6.5, 15.5, 6.5], [9.5, 16, 9.5], "#pole")]
    both = {**pole_only, "metal": "lamp_metal"}
    model("lighthouse_lamp", both, foot + cap)
    steps = []
    for i in range(5):
        r = 4 - 0.35 * i
        steps.append({"from": [8 - r, 2.5 + 2.5 * i, 8 - r], "to": [8 + r, 5 + 2.5 * i, 8 + r], "faces": {
            f: {"texture": "#lens" if f in ("north", "south") else "#pole", "uv": [0, 12.8 - 3.2 * i, 16, 16 - 3.2 * i]}
            for f in ("north", "south", "east", "west")}})
    model("lighthouse_lamp_item", {**both, "lens": "lighthouse_lens"}, foot + cap + steps)
    dump(out / "blockstates/lighthouse_lamp.json", {"variants": {"": {"model": f"{MOD}:block/lighthouse_lamp"}}})

    # LED tubes, on the floor facing up. x turns them to walls and ceiling, like an end rod.
    housing = metal((16, 16), (222, 224, 224), 8, light=6)
    texture("block/lighting/led_housing", housing)
    texture("block/lighting/led_housing_rusted", rust(metal((16, 16), (176, 170, 158), 9, light=10), 10, 34))
    tubes = {"cool": ((250, 253, 255), (196, 222, 250)), "neutral": ((255, 254, 248), (240, 230, 206)),
             "warm": ((255, 246, 224), (250, 212, 156)), "off": ((172, 176, 176), (138, 142, 142))}
    for name, colors in tubes.items():
        texture(f"block/lighting/led_{name}", tube(*colors))
        # Yellowed plastic
        old = tuple(tuple(int(c * f) for c, f in zip(color, (0.95, 0.9, 0.8))) for color in colors)
        texture(f"block/lighting/led_{name}_rusted", rust(tube(*old), 11, 7))
    directions = {"up": (0, 0), "down": (180, 0), "north": (90, 0), "south": (90, 180), "west": (90, 270), "east": (90, 90)}
    for block, suffix in (("led_tube_light", ""), ("rusted_led_tube_light", "_rusted")):
        def led(name, tube_texture, emission, turned):
            def part(frm, to, *args, **extra):
                if turned:
                    frm, to = [frm[2], frm[1], frm[0]], [to[2], to[1], to[0]]
                return box(frm, to, *args, **extra)
            lit = {"light_emission": emission, "shade": False} if emission else {}
            model(name, {"metal": "led_housing" + suffix, "tube": tube_texture + suffix, "particle": "led_housing" + suffix}, [
                part([0, 0, 6.25], [16, 1.25, 9.75], "#metal"),
                part([0, 1.25, 6.75], [0.75, 3, 9.25], "#metal"), part([15.25, 1.25, 6.75], [16, 3, 9.25], "#metal"),
                part([0.75, 1.25, 7], [15.25, 2.75, 9], "#tube", "up south north east west" if turned else "up north south", **lit)],
                display={"gui": {"rotation": [30, 45, 0], "translation": [0, 3, 0], "scale": [0.85, 0.85, 0.85]}})
        variants = {}
        for turned in (False, True):
            axis = "_turned" if turned else ""
            led(f"{block}_off{axis}", "led_off", 0, turned)
            for color in ("cool", "neutral", "warm"):
                for emission in (11, 13, 15):
                    led(f"{block}_{color}_{emission}{axis}", f"led_{color}", emission, turned)
            for facing, (x, y) in directions.items():
                def variant(name):
                    return {"model": f"{MOD}:block/{block}_{name}{axis}", "x": x, "y": y}
                where = f"facing={facing},turned={str(turned).lower()}"
                variants[f"lit=false,{where}"] = variant("off")
                variants[f"brightness=0,lit=true,{where}"] = variant("off")
                for color in ("cool", "neutral", "warm"):
                    for level in range(1, 16):
                        variants[f"brightness={level},color={color},lit=true,{where}"] = variant(f"{color}_{11 if level < 6 else 13 if level < 11 else 15}")
        dump(out / f"blockstates/{block}.json", {"variants": variants})

    # Invisible, only needs a particle texture
    dump(out / "models/block/lamp_light.json", {"textures": {"particle": f"{MOD}:block/lighting/lens_yellow"}})
    dump(out / "blockstates/lamp_light.json", {"variants": {"": {"model": f"{MOD}:block/lamp_light"}}})

    for block, item_model in zip(BLOCKS, ("high_pressure_sodium_lamp_item", "street_light_yellow", "lamp_pole_item",
                                        "lighthouse_lamp_item", "led_tube_light_cool_15", "rusted_led_tube_light_cool_15")):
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
