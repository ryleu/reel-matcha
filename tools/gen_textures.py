#!/usr/bin/env python3
"""Generates the minigame UI textures, models and item definitions, and the mod icon."""
import json
import math
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/reel_matcha"
SIZE = 32
C = SIZE / 2

# color palette
TRACK = (60, 37, 43, 255)
ZONE = (194, 214, 79, 255)
ZONE_EDGE = (132, 158, 52, 255)
POINTER = (236, 240, 241, 255)
POINTER_EDGE = (65, 68, 83, 255)
STUNNED = (201, 62, 62, 255)
STUNNED_EDGE = (99, 28, 38, 255)
WATER = (86, 190, 214, 255)
CLEAR = (0, 0, 0, 0)
NAVY = (22, 36, 82, 255)

R_INNER, R_OUTER = 11.0, 15.0
ZONE_WIDTHS = range(10, 360, 10)

ICON_SIZE = 512
ICON_PIXEL = 14
ICON_ZONES = [(angle, 20) for angle in range(0, 360, 60)]
ICON_POINTER_ANGLE = 135
# same ratio as the fish and ring scales in MinigameUi
ICON_FISH_SCALE = 0.45 / 1.3


def polar(x, y):
    """cartesian to polar coords, offset to be centered on pixels"""
    dx, dy = x + 0.5 - C, y + 0.5 - C
    return math.hypot(dx, dy), abs(math.degrees(math.atan2(dx, -dy)))


def ring():
    im = Image.new("RGBA", (SIZE, SIZE), CLEAR)
    for y in range(SIZE):
        for x in range(SIZE):
            r, _ = polar(x, y)
            if R_INNER <= r <= R_OUTER:
                im.putpixel((x, y), TRACK)
    return im


def zone(width):
    im = Image.new("RGBA", (SIZE, SIZE), CLEAR)
    for y in range(SIZE):
        for x in range(SIZE):
            r, a = polar(x, y)
            if R_INNER <= r <= R_OUTER and a <= width / 2:
                edge = r < R_INNER + 1 or r > R_OUTER - 1
                im.putpixel((x, y), ZONE_EDGE if edge else ZONE)
    return im


def pointer(fill, edge):
    im = Image.new("RGBA", (SIZE, SIZE), CLEAR)
    # needle from the center out past the edge of the ring
    for y in range(1, 13):
        half = 2 if y in (2, 3) else 1
        for x in range(16 - half - 1, 16 + half + 1):
            inner = 16 - half <= x < 16 + half and 1 < y < 12
            im.putpixel((x, y), fill if inner else edge)
    return im


def bar_frame():
    im = Image.new("RGBA", (SIZE, SIZE), CLEAR)
    for y in range(2, 30):
        for x in range(13, 19):
            if x in (13, 18) or y in (2, 29):
                im.putpixel((x, y), TRACK)
    return im


def bar_fill():
    im = Image.new("RGBA", (SIZE, SIZE), CLEAR)
    for y in range(3, 29):
        for x in range(14, 18):
            im.putpixel((x, y), WATER)
    return im


def icon(textures):
    """the dial as it looks in game, on a flat background"""
    side = SIZE * ICON_PIXEL
    dial = Image.new("RGBA", (side, side), CLEAR)

    def layer(image, clockwise_degrees=0, scale=1.0):
        # scale up before rotating so the pixels turn the way item displays do in game
        size = round(side * scale)
        image = image.resize((size, size), Image.NEAREST).rotate(-clockwise_degrees, Image.BICUBIC)
        offset = (side - size) // 2
        dial.alpha_composite(image, (offset, offset))

    layer(textures["ring"])
    layer(Image.open(ASSETS / "textures/item/gui/fish.png").convert("RGBA"), scale=ICON_FISH_SCALE)
    for angle, width in ICON_ZONES:
        layer(textures[f"zone_{width}"], angle)
    layer(textures["pointer"], ICON_POINTER_ANGLE)

    im = Image.new("RGBA", (ICON_SIZE, ICON_SIZE), NAVY)
    offset = (ICON_SIZE - side) // 2
    im.alpha_composite(dial, (offset, offset))
    return im


def main():
    textures = {
        "ring": ring(),
        "pointer": pointer(POINTER, POINTER_EDGE),
        "pointer_stunned": pointer(STUNNED, STUNNED_EDGE),
        "bar_frame": bar_frame(),
        "bar_fill": bar_fill(),
    }
    for width in ZONE_WIDTHS:
        textures[f"zone_{width}"] = zone(width)

    for name, image in textures.items():
        image.save(ASSETS / f"textures/item/gui/{name}.png")

    icon(textures).save(ASSETS / "icon.png")

    # "fish" is copied from Reel Fishing, but it also needs a model
    for name in [*textures, "fish"]:
        model = {
            "parent": "minecraft:item/generated",
            "textures": {"layer0": f"reel_matcha:item/gui/{name}"},
        }
        definition = {"model": {"type": "minecraft:model", "model": f"reel_matcha:item/gui/{name}"}}
        (ASSETS / f"models/item/gui/{name}.json").write_text(json.dumps(model, indent=2) + "\n")
        (ASSETS / f"items/gui/{name}.json").write_text(json.dumps(definition, indent=2) + "\n")


if __name__ == "__main__":
    main()
