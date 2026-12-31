"""Textures and models of the lighting blocks, all original. Called by generate_assets.py.

On its own (adds to what is already generated): python3 tools/generate_lighting.py
"""
import json
import math
import random
from pathlib import Path

from PIL import Image, ImageDraw

MOD = "fxw-s-industrial-blocks"
BLOCKS = ["high_pressure_sodium_lamp", "street_light", "lamp_pole", "lighthouse_lamp", "led_tube_light", "rusted_led_tube_light",
          "rotating_warning_light", "explosion_proof_light", "obstruction_light", "searchlight", "exhaust_vent",
          "bollard_light", "column_light", "column_light_base", "panel_light", "conduit", "hanging_rod", "light_switch"]
PIPE_SIZES = {"small": 2, "medium": 3.5, "large": 5.5}
PIPES = [f"{size}_{color}_{kind}" for color in ("white", "black") for size in PIPE_SIZES for kind in ("pipe", "valve_pipe")]
BLOCKS += PIPES
ROTATION = {"north": 0, "east": 90, "south": 180, "west": 270}
YELLOW, WHITE = ((255, 226, 140), (255, 176, 64)), ((255, 255, 255), (205, 226, 246))


def dump(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def metal(size, base, seed, light=14, rust=.025, grain=3):
    """Painted metal: vertical shading, a little noise and a few rust specks."""
    rng = random.Random(seed)
    img = Image.new("RGBA", size)
    for y in range(size[1]):
        for x in range(size[0]):
            shade = light * (1 - 2 * y / (size[1] - 1)) + rng.choice((-2, -1, 0, 0, 1, 2)) * grain
            color = [base[0] + shade, base[1] + shade, base[2] + shade]
            if rng.random() < rust:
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


def dome(center, edge, seed):
    """Coloured lens of a signal lamp, with ribs like pressed glass."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            d = min(1, abs((x + .5) / 8 - 1) ** 1.5 * .8 + abs((y + .5) / 8 - 1) ** 2 * .5)
            rib = (16, 0, -20, 0)[x % 4] + rng.choice((-4, 0, 4))
            img.putpixel((x, y), tuple(int(max(0, min(255, a + (b - a) * d + rib))) for a, b in zip(center, edge)) + (255,))
    return img


def smoke(size=64):
    """Four puffs: many soft blobs that thin out towards the edge."""
    img = Image.new("RGBA", (size * 2, size * 2))
    for kind in range(4):
        rng = random.Random(40 + kind)
        blobs = []
        for _ in range(26):
            angle, away = rng.random() * math.tau, rng.random() ** .7 * .55
            blobs.append((math.cos(angle) * away, math.sin(angle) * away, .16 + rng.random() * .22, rng.uniform(.35, .9)))
        for y in range(size):
            for x in range(size):
                u, v = (x + .5) / size * 2 - 1, (y + .5) / size * 2 - 1
                thick = sum(a * math.exp(-((u - bx) ** 2 + (v - by) ** 2) / (r * r)) for bx, by, r, a in blobs)
                edge = max(0, 1 - (u * u + v * v)) ** 1.2
                # Lit from above
                above = sum(a * math.exp(-((u - bx) ** 2 + (v - .16 - by) ** 2) / (r * r)) for bx, by, r, a in blobs)
                shade = int(max(150, min(255, 218 + 26 * (above - thick))))
                img.putpixel((kind % 2 * size + x, kind // 2 * size + y), (shade, shade, shade, int(255 * edge * (1 - math.exp(-.75 * thick)))))
    return img


def box(frm, to, texture, faces="down up north south west east", **extra):
    return {"from": frm, "to": to, **extra, "faces": {f: {"texture": texture} for f in faces.split()}}


# How bright polished metal is around a tube, in degrees from the right, counterclockwise
SHINE = ((0, .62), (45, .86), (100, 1), (150, .8), (195, .52), (240, .74), (290, .56), (330, .46), (360, .62))


def shine(angle):
    for (a, x), (b, y) in zip(SHINE, SHINE[1:]):
        if a <= angle <= b:
            return x + (y - x) * (1 - math.cos(math.pi * (angle - a) / (b - a))) / 2


def tube_metal(dark, bright):
    """Once around a tube from left to right, its ends below."""
    img = Image.new("RGBA", (32, 16))
    for x in range(32):
        for y in range(16):
            part = (shine(((x + .5) * 11.25 - 22.5) % 360) - .46) / .54 if y < 12 else .45
            img.putpixel((x, y), tuple(round(a + (b - a) * part) for a, b in zip(dark, bright)) + (255,))
    return img


def round_tube(radius, front, back, texture, ends="north south"):
    """Eight sides: two crossed boxes, and the same turned by 45 degrees."""
    half = radius * math.tan(math.pi / 8)
    elements = []
    for turn in (0, 45):
        for x, y, sides in ((radius, half, ("east", "west")), (half, radius, ("up", "down"))):
            element = box([round(8 - x, 4), round(8 - y, 4), front], [round(8 + x, 4), round(8 + y, 4), back], texture, " ".join(sides) + " " + ends)
            if turn:
                element["rotation"] = {"origin": [8, 8, 8], "axis": "z", "angle": turn}
            for face, data in element["faces"].items():
                if face in sides:
                    u = 2 * ({"east": 0, "up": 2, "west": 4, "down": 6}[face] + turn // 45)
                    data["uv"] = [u + 2, 0, u, 11] if face in ("east", "up") else [u, 0, u + 2, 11]
                    if face in ("east", "west"):
                        data["rotation"] = 90
                else:
                    data["uv"] = [1, 13, 2, 15]
            elements.append(element)
    return elements


def upright(elements):
    """The same parts with what was north now below."""
    faces = {"north": "down", "south": "up", "up": "south", "down": "north", "east": "east", "west": "west"}
    turned = []
    for element in elements:
        element = {**element, "from": [element["from"][i] for i in (0, 2, 1)], "to": [element["to"][i] for i in (0, 2, 1)],
                   "faces": {faces[side]: {key: value for key, value in face.items() if key != "rotation"} for side, face in element["faces"].items()}}
        if "rotation" in element:
            element["rotation"] = {"origin": [8, 8, 8], "axis": "y", "angle": 45}
        turned.append(element)
    return turned


def pipes(out, texture):
    """Their shape in the world is built by PipeShape, here are only the textures and what they look like as items."""
    plastic = {"white": (226, 225, 216), "black": (86, 88, 92)}
    clamp = {"white": (196, 198, 198), "black": (124, 126, 130)}
    for seed, color in enumerate(plastic):
        texture(f"block/misc/pipe_{color}", metal((16, 16), plastic[color], 300 + seed, 0, 0, 1))
        texture(f"block/misc/pipe_clamp_{color}", metal((16, 16), clamp[color], 310 + seed, 0, .05))
    display = {"gui": {"rotation": [30, 225, 0], "scale": [.75] * 3}, "ground": {"translation": [0, 3, 0], "scale": [.35] * 3}, "fixed": {"rotation": [0, 90, 0], "scale": [.7] * 3},
               "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [.375] * 3},
               "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [.4] * 3}, "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [.4] * 3}}
    for color in plastic:
        for size, radius in PIPE_SIZES.items():
            name = f"{size}_{color}"
            textures = {"particle": f"pipe_{color}", "pipe": f"pipe_{color}", "clamp": f"pipe_clamp_{color}", "hole": "pipe_hole"}
            open_end = []
            for end, face in ((-.02, "north"), (16.02, "south")):
                inside = round(radius * .6, 2)
                open_end.append(box([8 - inside, 8 - inside, end], [8 + inside, 8 + inside, end], "#hole", face))
            tube = round_tube(radius, 0, 16, "#pipe")
            plain = [*tube, *open_end, *round_tube(radius + .6, 7, 9, "#clamp")]
            cap = radius * .85 + .6
            below = 8 - min(radius + 2.6, 7.9)
            valve = upright([*round_tube(cap, below, 8 - radius - .8, "#pipe"), *round_tube(cap - .5, 8 - radius - .8, 8, "#pipe", "")])
            with_valve = [*tube, *open_end, *round_tube(radius + .6, 0, 2, "#pipe", "south"), *round_tube(radius + .6, 14, 16, "#pipe", "north"), *valve]
            for kind, elements in (("pipe", plain), ("valve_pipe", with_valve)):
                dump(out / f"models/block/{name}_{kind}_item.json", {"parent": "minecraft:block/block", "textures": {key: f"{MOD}:block/misc/{value}" for key, value in textures.items()},
                                                                       "elements": elements, "display": display})
                dump(out / f"models/block/{name}_{kind}.json", {"textures": {"particle": f"{MOD}:block/misc/pipe_{color}"}})
                dump(out / f"blockstates/{name}_{kind}.json", {"variants": {"": {"model": f"{MOD}:block/{name}_{kind}"}}})
    texture("block/misc/pipe_hole", Image.new("RGBA", (16, 16), (26, 26, 28, 255)))


def zoom_lens(on):
    """One thick lens, behind it a square LED that looks larger than it is."""
    img = Image.new("RGBA", (32, 32))
    for x in range(32):
        for y in range(32):
            a, b = x - 15.5, y - 15.5
            d = math.hypot(a, b) / 16
            if d > 1:
                continue
            if on:
                color = [int(255 - 70 * d ** 3), int(255 - 34 * d ** 3), 255]
            elif max(abs(a), abs(b)) < 5:
                color = [226, 200, 104]
            else:
                color = [int(c * (1.05 - .4 * d)) for c in (150, 170, 184)]
            if not on and 9 < math.hypot(a, b) < 12 and a < -2 and b < -2:
                color = [226, 236, 242]
            img.putpixel((x, y), tuple(color) + (255,))
    return img


def led_array(on):
    """Many LEDs, each in its own small mirror."""
    spots = [(15.5, 15.5)] + [(15.5 + round(r * math.cos(2 * math.pi * i / n)), 15.5 + round(r * math.sin(2 * math.pi * i / n))) for r, n in ((6.2, 6), (12.3, 12)) for i in range(n)]
    img = Image.new("RGBA", (32, 32))
    for x in range(32):
        for y in range(32):
            if math.hypot(x - 15.5, y - 15.5) > 16:
                continue
            d = min(math.hypot(x - a, y - b) for a, b in spots)
            if on:
                color = (255, 255, 255) if d < 1.9 else (226, 241, 255) if d < 2.8 else (164, 192, 220)
            else:
                color = (236, 204, 92) if d < 1.2 else (176, 182, 188) if d < 2.8 else (40, 42, 46)
            img.putpixel((x, y), color + (255,))
    return img


def flashlight_icon(parts, on):
    """Lies across the picture, the light at the top right. Parts: from, to, half as wide, darkest and brightest colour"""
    img = Image.new("RGBA", (16, 16))
    body = {}
    for x in range(16):
        for y in range(16):
            # Along the light from the bottom left corner, and away from its middle
            along, off = (x + 16 - y) / math.sqrt(2), (x + y - 14) / math.sqrt(2)
            for start, end, half, dark, bright in parts:
                if start <= along < end and abs(off) <= half:
                    part = max(0, 1 - abs(off / half + .35) / 1.35)
                    body[x, y] = tuple(round(a + (b - a) * part) for a, b in zip(dark, bright))
    end, half = parts[-1][1:3]
    for x in range(16):
        for y in range(16):
            along, off = (x + 16 - y) / math.sqrt(2), abs(x + y - 14) / math.sqrt(2)
            if (x, y) in body:
                img.putpixel((x, y), body[x, y] + (255,))
            elif any(near in body for near in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1))):
                img.putpixel((x, y), (22, 24, 28, 255) if not on or along < end else (170, 206, 236, 255))
            elif on and along > end + 1 and off < half + (along - end) * .5 and (x + 2 * y) % 3:
                img.putpixel((x, y), (214, 238, 255, 255))
    return img


def flashlights(out, texture):
    """Both flashlights: a flat picture in the inventory, a few tubes in the hand. Their light points north."""
    silver, black, steel = ((120, 126, 134), (250, 252, 255)), ((20, 21, 24), (84, 88, 94)), ((84, 88, 94), (206, 211, 218))
    for name, colors in (("silver", silver), ("black", black), ("steel", steel)):
        texture(f"item/flashlight_{name}", tube_metal(*colors))
    for state in ("off", "on"):
        texture(f"item/flashlight_lens_{state}", zoom_lens(state == "on"))
        texture(f"item/strong_flashlight_lens_{state}", led_array(state == "on"))
        screen = Image.new("RGBA", (16, 16), (12, 16, 20, 255))
        if state == "on":
            # A charge of four bars
            for x in range(16):
                for y in range(4, 12):
                    if x % 4 in (1, 2):
                        screen.putpixel((x, y), (96, 220, 255, 255))
        texture(f"item/strong_flashlight_screen_{state}", screen)

    slim = [*round_tube(1.5, 1, 4.8, "#silver"), *round_tube(1.15, 4.8, 5.4, "#steel", "south"), *round_tube(1, 5.4, 14, "#silver", ""), *round_tube(1.15, 14, 15.2, "#silver"), *round_tube(.6, 15.2, 15.6, "#black", "south")]
    thick = [*round_tube(5.3, 0, .9, "#steel"), *round_tube(5, .9, 4.6, "#black", "south"), *round_tube(3.8, 4.6, 8, "#black", "")]
    for front in (5.1, 6.1, 7.1):
        thick += round_tube(4.8, front, front + .5, "#black")
    thick += [*round_tube(3.4, 8, 9.4, "#steel"), *round_tube(2.7, 9.4, 15.4, "#black", ""), *round_tube(3, 15.4, 16.4, "#steel")]
    lens = lambda state: (240, 250, 255) if state == "on" else (150, 160, 168)
    for name, shape, radius, front, grip in (("flashlight", slim, 1.3, 1, 11), ("strong_flashlight", thick, 4.8, 0, 12.4)):
        strong = name == "strong_flashlight"
        parts = {}
        for state in ("off", "on"):
            glow = {"light_emission": 15, "shade": False} if state == "on" else {}
            glass = (lens(state),) * 2
            texture(f"item/{name}_{state}", flashlight_icon(
                [(1.9, 2.9, 2.2, *steel), (2.9, 7.7, 1.5, *black), (7.7, 8.4, 2.2, *steel), (8.4, 9.1, 4.3, *black), (9.1, 9.8, 3, *black), (9.8, 12.6, 4.3, *black), (12.6, 13.3, 4.3, *steel), (13.3, 14.4, 3.6, *glass)] if strong
                else [(2.2, 10.4, .8, *silver), (10.4, 13.7, 1.5, *silver), (13.7, 14.6, 1.5, *glass)], state == "on"))
            dump(out / f"models/item/{name}_{state}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/{name}_{state}"}})
            light = box([8 - radius, 8 - radius, front - .03], [8 + radius, 8 + radius, front - .03], "#lens", "north", **glow)
            light["faces"]["north"]["uv"] = [0, 0, 16, 16]
            textures = {"particle": "flashlight_silver", "silver": "flashlight_silver", "steel": "flashlight_steel", "black": "flashlight_black", "lens": f"{name}_lens_{state}"}
            elements = shape + [light]
            if state == "on":
                # In full light, FlashlightTint makes it as dark as its surroundings.
                elements = [{**element, "light_emission": 15, "faces": {side: {**face, "tintindex": 0} for side, face in element["faces"].items()}} for element in shape] + [light]
            if strong:
                textures.update(particle="flashlight_black", screen=f"{name}_screen_{state}")
                elements.append(box([6.9, 11.3, 8.2], [9.1, 11.5, 9.2], "#black"))
                screen = box([7.1, 11.52, 8.35], [8.9, 11.52, 9.05], "#screen", "up", **glow)
                screen["faces"]["up"]["uv"] = [0, 0, 16, 16]
                elements.append(screen)
            # Forward from an arm that hangs down, or along the arm that points it
            size = .72 if strong else .85
            reach = round((8 - grip) * size, 2)
            third = {"rotation": [0 if state == "on" else 90, 0, 0], "translation": [0, 1.5, reach] if state == "on" else [0, 1, -1], "scale": [size] * 3}
            first = {"rotation": [4, 6, 0], "translation": [0, 2.2, 3] if strong else [0, 3.4, 4], "scale": [.45 if strong else .7] * 3}
            dump(out / f"models/item/{name}_{state}_in_hand.json", {
                "gui_light": "front",
                "textures": {key: f"{MOD}:item/{value}" for key, value in textures.items()},
                "elements": elements,
                "display": {"thirdperson_righthand": third, "thirdperson_lefthand": third, "firstperson_righthand": first, "firstperson_lefthand": first}})
            parts[state] = {"type": "minecraft:select", "property": "minecraft:display_context",
                            "cases": [{"when": ["gui", "ground", "fixed", "on_shelf"], "model": {"type": "minecraft:model", "model": f"{MOD}:item/{name}_{state}"}}],
                            "fallback": {"type": "minecraft:model", "model": f"{MOD}:item/{name}_{state}_in_hand", **({"tints": [{"type": f"{MOD}:flashlight"}]} if state == "on" else {})}}
        dump(out / f"items/{name}.json", {"model": {"type": "minecraft:condition", "property": "minecraft:has_component", "component": f"{MOD}:switched_on",
                                                    "on_true": parts["on"], "on_false": parts["off"]}})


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

    # Panel light: a frame around a diffuser that is set back a little, mounted like the tubes
    for name, (center, edge) in tubes.items():
        img = Image.new("RGBA", (16, 16))
        for x in range(16):
            for y in range(16):
                d = max(abs((x + .5) / 8 - 1), abs((y + .5) / 8 - 1)) ** 4
                img.putpixel((x, y), tuple(int(a + (b - a) * d * .8) for a, b in zip(center, edge)) + (255,))
        texture(f"block/lighting/panel_{name}", img)
    variants = {}
    for along_z in (False, True):
        axis = "_turned" if along_z else ""
        for color in ("off", "cool", "neutral", "warm"):
            for emission in (0,) if color == "off" else (11, 13, 15):
                elements = [box([0, 0, 4], [16, 2, 4.75], "#metal"), box([0, 0, 11.25], [16, 2, 12], "#metal"),
                            box([0, 0, 4.75], [.75, 2, 11.25], "#metal", "down up west east"), box([15.25, 0, 4.75], [16, 2, 11.25], "#metal", "down up west east"),
                            box([.75, 0, 4.75], [15.25, 0, 11.25], "#metal", "down"),
                            box([.75, 1.6, 4.75], [15.25, 1.6, 11.25], "#light", "up", **({"light_emission": emission, "shade": False} if emission else {}))]
                elements[-1]["faces"]["up"]["uv"] = [0, 0, 16, 16]
                if along_z:
                    swap = {"north": "west", "south": "east", "west": "north", "east": "south", "up": "up", "down": "down"}
                    for part in elements:
                        for corner in ("from", "to"):
                            part[corner] = part[corner][::-1]
                        part["faces"] = {swap[face]: value for face, value in part["faces"].items()}
                name = f"panel_light_{color}" + (f"_{emission}" if emission else "") + axis
                model(name, {"metal": "led_housing", "light": f"panel_{color}", "particle": "led_housing"}, elements,
                      display={"gui": {"rotation": [30, 45, 0], "translation": [0, 3, 0], "scale": [0.85, 0.85, 0.85]}})
        for facing, (x, y) in directions.items():
            where = f"facing={facing},turned={str(along_z).lower()}"
            for state, name in [("lit=false", "off"), ("brightness=0,lit=true", "off")] + [
                    (f"brightness={level},color={color},lit=true", f"{color}_{11 if level < 6 else 13 if level < 11 else 15}")
                    for color in ("cool", "neutral", "warm") for level in range(1, 16)]:
                variants[f"{state},{where}"] = {"model": f"{MOD}:block/panel_light_{name}{axis}", "x": x, "y": y}
    dump(out / "blockstates/panel_light.json", {"variants": variants})

    # Conduit: see ConduitBlock for its four arms. Models for floor, ceiling and a wall to the south, turned by y.
    # With smooth light, or a long run would change its brightness at every block.
    plastic = Image.new("RGBA", (16, 16))
    rng = random.Random(41)
    for x in range(16):
        for y in range(16):
            gray = 226 + rng.choice((-3, 0, 0, 0, 3))
            plastic.putpixel((x, y), (gray, gray + 1, gray, 255))
    texture("block/lighting/conduit", plastic)
    axes = {"east": (0, 1), "west": (0, -1), "up": (1, 1), "down": (1, -1), "south": (2, 1), "north": (2, -1)}

    def conduit_part(facing, side, start, end, low, high, half, texture="#pipe", **extra):
        """from the middle to the side, from the surface, and half of the width"""
        frm, to = [8 - half] * 3, [8 + half] * 3
        (along, ahead), (away, front) = axes[side], axes[facing]
        frm[along], to[along] = (8 + start, 8 + end) if ahead > 0 else (8 - end, 8 - start)
        frm[away], to[away] = (low, high) if front > 0 else (16 - high, 16 - low)
        part = box(frm, to, texture, **extra)
        for face, value in part["faces"].items():
            # Some reach out of the block, where the texture ends
            width, height = [min(16, to[i] - frm[i]) for i in range(3) if i != axes[face][0]]
            value["uv"] = [0, 0, width, height]
        return part

    opposite = {"up": "down", "down": "up", "north": "south", "south": "north", "east": "west", "west": "east"}
    looks = {"pipe": "conduit", "particle": "conduit"}
    arm_names = ("first", "second", "third", "fourth")
    parts = []
    for facing in ("up", "down", "north"):
        flat = facing != "north"
        sides = ("north", "east", "south", "west") if flat else ("up", "east", "down", "west")
        turns = [(facing, 0)] if flat else [(name, y) for name, y in ROTATION.items()]
        place = {"up": "floor", "down": "ceiling", "north": "wall"}[facing]
        for i, side in enumerate(sides):
            for arm in ("pipe", "lamp", "bend"):
                elements = [conduit_part(facing, side, 0, 14.25 if arm == "lamp" else 8, 0, 1.5, .75)]
                if arm == "bend":
                    elements.append(conduit_part(facing, side, 6.5, 8, 1.5, 16, .75))
                model(f"conduit_{place}_{side}_{arm}", looks, elements, ambientocclusion=True)
                for name, y in turns:
                    parts.append({"when": {"facing": name, arm_names[i]: arm}, "apply": {"model": f"{MOD}:block/conduit_{place}_{side}_{arm}", "y": y}})
        # A clip holds a straight one, a box covers where it turns or branches.
        model(f"conduit_{place}_clip", looks, [conduit_part(facing, sides[0], -.75, .75, 0, 1.75, 1.5)], ambientocclusion=True)
        model(f"conduit_{place}_clip_across", looks, [conduit_part(facing, sides[1], -.75, .75, 0, 1.75, 1.5)], ambientocclusion=True)
        model(f"conduit_{place}_box", looks, [conduit_part(facing, sides[0], -2, 2, 0, 2, 2)], ambientocclusion=True)
        some = "pipe|lamp|bend"
        for name, y in turns:
            def when(*states):
                return {"facing": name, **{arm_names[i]: state for i, state in enumerate(states)}}
            parts.append({"when": when(some, "none", some, "none"), "apply": {"model": f"{MOD}:block/conduit_{place}_clip", "y": y}})
            parts.append({"when": when("none", some, "none", some), "apply": {"model": f"{MOD}:block/conduit_{place}_clip_across", "y": y}})
            parts.append({"when": {"OR": [{"facing": name, arm_names[a]: some, arm_names[(a + 1) % 4]: some} for a in range(4)]},
                          "apply": {"model": f"{MOD}:block/conduit_{place}_box", "y": y}})
    dump(out / "blockstates/conduit.json", {"multipart": parts})
    model("conduit_item", looks, [conduit_part("up", "east", -8, 8, 0, 1.5, .75), conduit_part("up", "east", -.75, .75, 0, 1.75, 1.5)],
          display={"gui": {"rotation": [30, 45, 0], "translation": [0, 3, 0], "scale": [0.95, 0.95, 0.95]}})

    # Hanging rod: a pipe with a cup at the ceiling, or up to the conduit in the block above, and a socket on the lamp.
    # Conduits beside its upper end come to a box in place of the cup.
    pipe = box([7.5, 0, 7.5], [8.5, 16, 8.5], "#pipe", "north south west east")
    cup = box([6, 14.75, 6], [10, 16, 10], "#pipe")
    socket = box([7, 0, 7], [9, 1.5, 9], "#pipe")
    longer = box([7.5, 16, 7.5], [8.5, 30.6, 8.5], "#pipe", "north south west east")
    joint = box([6, 29.8, 6], [10, 31.95, 10], "#pipe")
    for face in longer["faces"].values():
        face["uv"] = [7.5, 0, 8.5, 14.6]
    for face, value in joint["faces"].items():
        value["uv"] = [6, 6, 10, 10 if face in ("up", "down") else 8.15]
    for name, elements in (("", [pipe]), ("_top", [cup]), ("_conduit", [longer, joint]), ("_bottom", [socket])):
        model("hanging_rod" + name, looks, elements, ambientocclusion=True)
    sides = ("north", "east", "south", "west")
    dump(out / "blockstates/hanging_rod.json", {"multipart": [
        {"apply": {"model": f"{MOD}:block/hanging_rod"}},
        {"when": {"bottom": "true"}, "apply": {"model": f"{MOD}:block/hanging_rod_bottom"}},
        {"when": {"top": "true", "conduit": "true"}, "apply": {"model": f"{MOD}:block/hanging_rod_conduit"}},
        {"when": {"top": "true", "conduit": "false", **{side: "false" for side in sides}}, "apply": {"model": f"{MOD}:block/hanging_rod_top"}},
        {"when": {"OR": [{side: "true"} for side in sides]}, "apply": {"model": f"{MOD}:block/conduit_ceiling_box"}},
        *({"when": {side: "true"}, "apply": {"model": f"{MOD}:block/conduit_ceiling_{side}_pipe"}} for side in sides)]})
    model("hanging_rod_item", looks, [pipe, cup, socket], display={"gui": {"rotation": [30, 45, 0], "scale": [0.95, 0.95, 0.95]}})

    # Light switch: a square plate with a rocker, pressed in on one half, and a small light that shows whether it is on
    texture("block/lighting/switch_plate", metal((16, 16), (240, 240, 236), 51, 0, 0, 1))
    texture("block/lighting/switch_gap", Image.new("RGBA", (16, 16), (132, 134, 134, 255)))
    texture("block/lighting/switch_on", Image.new("RGBA", (16, 16), (96, 232, 120, 255)))
    texture("block/lighting/switch_off", Image.new("RGBA", (16, 16), (236, 92, 56, 255)))
    parts = []

    def switch(facing, up, down, on):
        raised = down if on else up
        return [conduit_part(facing, up, -4, 4, 0, 1.75, 4), conduit_part(facing, up, -3.25, 3.25, 1.75, 1.8, 3.25, "#gap"), conduit_part(facing, up, -3, 3, 1.75, 1.95, 3, "#plate"),
                conduit_part(facing, raised, .1, 3, 1.95, 2.5, 3, "#plate"),
                conduit_part(facing, down, 2, 2.6, 1.9, 2.55 if on else 2, .6, "#light", light_emission=10, shade=False)]

    for facing in ("up", "down", "north"):
        flat = facing != "north"
        sides = ("north", "east", "south", "west") if flat else ("up", "east", "down", "west")
        place = {"up": "floor", "down": "ceiling", "north": "wall"}[facing]
        for name, y in [(facing, 0)] if flat else ROTATION.items():
            for on in (True, False):
                parts.append({"when": {"facing": name, "on": str(on).lower()}, "apply": {"model": f"{MOD}:block/light_switch_{place}_{'on' if on else 'off'}", "y": y}})
            for i, side in enumerate(sides):
                parts.append({"when": {"facing": name, arm_names[i]: "true"}, "apply": {"model": f"{MOD}:block/light_switch_{place}_{side}", "y": y}})
        for on in (True, False):
            model(f"light_switch_{place}_{'on' if on else 'off'}", {**looks, "plate": "switch_plate", "gap": "switch_gap", "light": "switch_on" if on else "switch_off"}, switch(facing, sides[0], sides[2], on), ambientocclusion=True)
        for side in sides:
            model(f"light_switch_{place}_{side}", looks, [conduit_part(facing, side, 3.9, 8, 0, 1.5, .75)], ambientocclusion=True)
    dump(out / "blockstates/light_switch.json", {"multipart": parts})
    item = switch("south", "up", "down", True)
    for part in item:
        # Into the middle, where items are turned
        part["from"][2] += 7
        part["to"][2] += 7
    model("light_switch_item", {**looks, "plate": "switch_plate", "gap": "switch_gap", "light": "switch_on"}, item, gui_light="front", display={
        "gui": {"rotation": [10, -20, 0], "scale": [1.7, 1.7, 1.7]}, "fixed": {"rotation": [0, 180, 0], "scale": [1.5, 1.5, 1.5]}, "ground": {"translation": [0, 3, 0], "scale": [.5, .5, .5]}})

    # Everything below stands on the floor facing up, and is turned like the tubes.
    def turned(name, states):
        """states: what a state is called in the block state file, and its model"""
        dump(out / f"blockstates/{name}.json", {"variants": {
            f"{state}{',' if state else ''}facing={facing}": {"model": f"{MOD}:block/{state_model}", "x": x, "y": y}
            for state, state_model in states.items() for facing, (x, y) in directions.items()}})

    def lit(emission):
        return {"light_emission": emission, "shade": False} if emission else {}

    texture("block/lighting/signal_base", metal((16, 16), (58, 60, 62), 21, light=8))
    for color, (center, edge) in {"orange": ((255, 190, 70), (240, 104, 8)), "red": ((255, 96, 70), (206, 18, 12))}.items():
        texture(f"block/lighting/signal_{color}", dome(center, edge, 22))
        texture(f"block/lighting/signal_{color}_off", dome(tuple(c * .5 for c in center), tuple(c * .42 for c in edge), 22))
    signal = {"base": "signal_base", "metal": "lamp_metal", "particle": "signal_base"}
    small_item = {"gui": {"rotation": [30, 45, 0], "translation": [0, 3, 0], "scale": [0.95, 0.95, 0.95]}}

    # Rotating warning light
    states = {}
    for color in ("orange", "red"):
        for on in (True, False):
            name = f"rotating_warning_light_{color}" + ("" if on else "_off")
            model(name, {**signal, "dome": f"signal_{color}" + ("" if on else "_off")}, [
                box([3.5, 0, 3.5], [12.5, 1.5, 12.5], "#base"), box([4.25, 1.5, 4.25], [11.75, 3, 11.75], "#metal"),
                box([5, 3, 5], [11, 10, 11], "#dome", "up north south west east", **lit(12 if on else 0)),
                box([5.75, 10, 5.75], [10.25, 11, 10.25], "#dome", "up north south west east", **lit(12 if on else 0))], display=small_item)
            states[f"color={color},lit={str(on).lower()}"] = name
    turned("rotating_warning_light", states)

    # Aviation obstruction light. The flash is drawn by the client, the lens only glows a little.
    states = {}
    for on in (True, False):
        name = "obstruction_light" + ("" if on else "_off")
        model(name, {**signal, "dome": "signal_red" + ("" if on else "_off")}, [
            box([5.5, 0, 5.5], [10.5, 1, 10.5], "#base"), box([7, 1, 7], [9, 3, 9], "#metal"), box([5, 3, 5], [11, 4, 11], "#base"),
            box([5.5, 4, 5.5], [10.5, 9, 10.5], "#dome", "up north south west east", **lit(6 if on else 0)), box([6.5, 9, 6.5], [9.5, 10, 9.5], "#base")], display=small_item)
        states[f"lit={str(on).lower()}"] = name
    turned("obstruction_light", states)

    # Explosion-proof light: glass behind a cage
    cage = [box([4, 0, 4], [12, 2, 12], "#metal"), box([5, 2, 5], [11, 3, 11], "#metal")]
    cage += [box([4.6, 2, 7.6], [5.1, 10.5, 8.4], "#metal"), box([10.9, 2, 7.6], [11.4, 10.5, 8.4], "#metal"),
             box([7.6, 2, 4.6], [8.4, 10.5, 5.1], "#metal"), box([7.6, 2, 10.9], [8.4, 10.5, 11.4], "#metal"),
             box([4.6, 10.5, 7.6], [11.4, 11, 8.4], "#metal"), box([7.6, 10.5, 4.6], [8.4, 11, 11.4], "#metal")]
    for y in (5, 8):
        cage += [box([4.8, y, 4.8], [11.2, y + .5, 5.2], "#metal"), box([4.8, y, 10.8], [11.2, y + .5, 11.2], "#metal"),
                 box([4.8, y, 5.2], [5.2, y + .5, 10.8], "#metal"), box([10.8, y, 5.2], [11.2, y + .5, 10.8], "#metal")]
    states = {}
    for color in ("cool", "neutral", "warm"):
        for emission in (0, 11, 13, 15):
            name = f"explosion_proof_light_{color}_{emission}"
            model(name, {**metal_only, "glass": f"led_{color}" if emission else "led_off"}, cage + [
                box([6, 3, 6], [10, 9, 10], "#glass", "up north south west east", **lit(emission))], display=small_item)
        for level in range(16):
            states[f"brightness={level},color={color}"] = f"explosion_proof_light_{color}_{0 if level == 0 else 11 if level < 6 else 13 if level < 11 else 15}"
    turned("explosion_proof_light", states)

    # Searchlight: only the foot, the head is added by the client
    foot = [box([3, 0, 3], [13, 1.5, 13], "#metal"), box([5, 1.5, 5], [11, 4, 11], "#metal")]
    model("searchlight", metal_only, foot)
    model("searchlight_item", {**metal_only, "lens": "lens_white"}, foot + [
        box([2.2, 4, 6.8], [13.8, 5, 9.2], "#metal"), box([2.2, 5, 6.8], [3, 12, 9.2], "#metal"), box([13, 5, 6.8], [13.8, 12, 9.2], "#metal"),
        box([4, 6.5, 4.5], [12, 15.5, 11.5], "#metal"), box([3.5, 7.5, 4.5], [12.5, 14.5, 11.5], "#metal"), box([3.2, 6.2, 4], [12.8, 15.8, 4.5], "#metal"),
        box([4, 7, 3.9], [12, 15, 4], "#lens", "north", light_emission=15, shade=False)], display={
        "gui": {"rotation": [20, 145, 0], "scale": [0.75, 0.75, 0.75]}})
    dump(out / "blockstates/searchlight.json", {"variants": {"": {"model": f"{MOD}:block/searchlight"}}})

    # Vent for steam and smoke
    texture("block/lighting/vent", metal((16, 16), (118, 120, 120), 23))
    soot = metal((16, 16), (30, 29, 28), 24, light=0)
    texture("block/lighting/vent_inside", soot)
    texture("effect/smoke", smoke())
    dump(out / "textures/effect/smoke.png.mcmeta", {"texture": {"blur": True}})
    model("exhaust_vent", {"vent": "vent", "metal": "lamp_metal", "inside": "vent_inside", "particle": "vent"}, [
        box([2, 0, 2], [14, 1.5, 14], "#metal"), box([3.5, 1.5, 3.5], [12.5, 13, 12.5], "#vent", "north south west east"),
        box([3.25, 6, 3.25], [12.75, 7, 12.75], "#metal"), box([4, 12, 4], [12, 12.5, 12], "#inside", "up"),
        box([3, 12, 3], [13, 16, 4.25], "#metal"), box([3, 12, 11.75], [13, 16, 13], "#metal"),
        box([3, 12, 4.25], [4.25, 16, 11.75], "#metal"), box([11.75, 12, 4.25], [13, 16, 11.75], "#metal"),
        box([4.25, 14.5, 7.6], [11.75, 15, 8.4], "#metal"), box([7.6, 14.5, 4.25], [8.4, 15, 11.75], "#metal")])
    turned("exhaust_vent", {"": "exhaust_vent"})

    # Bollard light: round, so it is made of slabs that are turned by 45 degrees
    def round_part(radius, y0, y1, part_texture, faces="up down north south west east", **extra):
        half = radius * math.tan(math.pi / 8)
        turn = {"rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45}}
        slabs = []
        for i, (x, z, more) in enumerate(((half, radius, {}), (radius, half, {}), (half, radius, turn), (radius, half, turn))):
            # Not quite the same height, or their ends would flicker
            y = y1 - .01 * i
            slabs.append(box([8 - x, y0 + .01 * i, 8 - z], [8 + x, y, 8 + z], part_texture, faces, **more, **extra))
        return slabs

    white = metal((16, 16), (206, 210, 212), 31, light=4)
    for at in [(x, y) for x in range(16) for y in range(16)]:
        # Paint without rust
        gray = sum(white.getpixel(at)[:3]) / 3
        gray = 208 + (gray - 208) * .35
        white.putpixel(at, (int(gray - 2), int(gray + 1), int(gray + 3), 255))
    texture("block/lighting/bollard", white)
    black = metal((16, 16), (24, 25, 27), 32, light=0)
    for at in [(x, y) for x in range(16) for y in range(16)]:
        # Powder coating, no rust
        black.putpixel(at, tuple(int(20 + (sum(black.getpixel(at)[:3]) / 3 - 20) * .4) + c for c in (0, 0, 1)) + (255,))
    texture("block/lighting/column_base", black)
    states = {}
    for color in ("cool", "neutral", "warm"):
        for emission in (0, 11, 13, 15):
            name = f"bollard_light_{color}_{emission}"
            bars = [box([8 - .25, 10, 5.2], [8.25, 14.5, 5.6], "#black"), box([7.75, 10, 10.4], [8.25, 14.5, 10.8], "#black"),
                    box([5.2, 10, 7.75], [5.6, 14.5, 8.25], "#black"), box([10.4, 10, 7.75], [10.8, 14.5, 8.25], "#black")]
            bars += [{**bar, "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45}} for bar in bars]
            model(name, {"post": "bollard", "black": "column_base", "glass": f"led_{color}" if emission else "led_off", "particle": "bollard"},
                  round_part(3.2, 0, .5, "#post") + round_part(2.5, .5, 9.25, "#post", "north south west east") + round_part(2.75, 9.25, 10, "#black")
                  + round_part(2.3, 10, 14.5, "#glass", "north south west east", **lit(emission)) + bars + round_part(2.9, 14.5, 15.5, "#post"),
                  display={"gui": {"rotation": [20, 45, 0], "scale": [0.95, 0.95, 0.95]}})
        for level in range(16):
            states[f"brightness={level},color={color}"] = {"model": f"{MOD}:block/bollard_light_{color}_{0 if level == 0 else 11 if level < 6 else 13 if level < 11 else 15}"}
    dump(out / "blockstates/bollard_light.json", {"variants": states})

    # Column light: nothing at the ends of a block, so that a column has no seams. Its texture is the same at any height.
    column = [[6, 0, 6], [10, 16, 10]]
    sides = "north south west east"
    parts = []
    for color, (center, edge) in {"cool": ((255, 255, 255), (222, 238, 255)), "neutral": ((255, 255, 252), (250, 244, 230)),
                                  "warm": ((255, 252, 240), (255, 234, 192)), "off": ((186, 190, 190), (160, 164, 164))}.items():
        img = Image.new("RGBA", (16, 16))
        for x in range(16):
            d = abs((x + .5) / 8 - 1) ** 2
            for y in range(16):
                img.putpixel((x, y), tuple(int(a + (b - a) * d) for a, b in zip(center, edge)) + (255,))
        texture(f"block/lighting/column_{color}", img)
        for emission in (0,) if color == "off" else (11, 13, 15):
            body = {**box(*column, "#light", sides, **lit(emission))}
            for face in body["faces"].values():
                face["uv"] = [0, 0, 16, 16]
            name = "column_light_off" if color == "off" else f"column_light_{color}_{emission}"
            model(name, {"light": f"column_{color}", "particle": "column_base"}, [body])
            when = {"brightness": "0"} if color == "off" else {"color": color, "brightness": {11: "1|2|3|4|5", 13: "6|7|8|9|10", 15: "11|12|13|14|15"}[emission]}
            parts.append({"when": when, "apply": {"model": f"{MOD}:block/{name}"}})
            if name == "column_light_warm_15":
                lamp_body = body
    only_black = {"black": "column_base", "particle": "column_base"}
    cap, foot = box([5.98, 15.5, 5.98], [10.02, 16, 10.02], "#black"), box([5.98, 0, 5.98], [10.02, .5, 10.02], "#black")
    model("column_light_cap", only_black, [cap])
    model("column_light_foot", only_black, [foot])
    model("column_light_item", {**only_black, "light": "column_warm"}, [lamp_body, cap, foot])
    model("column_light_base", only_black, [box(*column, "#black")])
    parts += [{"when": {"up": "false"}, "apply": {"model": f"{MOD}:block/column_light_cap"}}, {"when": {"down": "false"}, "apply": {"model": f"{MOD}:block/column_light_foot"}}]
    dump(out / "blockstates/column_light.json", {"multipart": parts})
    dump(out / "blockstates/column_light_base.json", {"variants": {"": {"model": f"{MOD}:block/column_light_base"}}})

    # Invisible, only needs a particle texture
    dump(out / "models/block/lamp_light.json", {"textures": {"particle": f"{MOD}:block/lighting/lens_yellow"}})
    dump(out / "blockstates/lamp_light.json", {"variants": {"": {"model": f"{MOD}:block/lamp_light"}}})

    pipes(out, texture)
    for block, item_model in zip(BLOCKS, ("high_pressure_sodium_lamp_item", "street_light_yellow", "lamp_pole_item",
                                        "lighthouse_lamp_item", "led_tube_light_cool_15", "rusted_led_tube_light_cool_15",
                                        "rotating_warning_light_orange", "explosion_proof_light_warm_13", "obstruction_light", "searchlight_item", "exhaust_vent",
                                        "bollard_light_cool_15", "column_light_item", "column_light_base", "panel_light_cool_15", "conduit_item", "hanging_rod_item", "light_switch_item", *(f"{pipe}_item" for pipe in PIPES))):
        dump(out / f"items/{block}.json", {"model": {"type": "minecraft:model", "model": f"{MOD}:block/{item_model}"}})
        dump(data / MOD / f"loot_table/blocks/{block}.json", {
            "type": "minecraft:block",
            "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{MOD}:{block}"}],
                       "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    flashlights(out, texture)
    # Trees may grow through the light of a lamp
    dump(data / "minecraft/tags/block/replaceable_by_trees.json", {"values": [f"{MOD}:lamp_light"]})


if __name__ == "__main__":
    resources = Path(__file__).resolve().parent.parent / "src/main/resources"
    generate(resources / f"assets/{MOD}", resources / "data")
