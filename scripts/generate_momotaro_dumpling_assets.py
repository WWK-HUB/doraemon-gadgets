"""Builds the Momotaro dumpling's 32x32 item icon from image/桃太郎饭团.png as the style reference.

The artwork shows a rice dumpling wrapped in woven golden straw, tied with a red ribbon bow
at the top right, and a white label carrying a pink peach on the front. The icon keeps those
three identifiers: a round golden bundle with diagonal weave shading, a red knot with ribbon
tails, and a white diamond label with a peach.

Run from any directory with Python 3 and Pillow:
    python scripts/generate_momotaro_dumpling_assets.py
"""
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/doraemon_gadgets'
OUT_ICON = ASSETS / 'textures/item/momotaro_dumpling.png'
PREVIEW = ROOT / 'build' / 'momotaro_dumpling_preview.png'

SIZE = 32
# Palette sampled from the reference artwork's colour families.
OUTLINE = (74, 52, 24, 255)
GOLD = (239, 208, 92, 255)
GOLD_D = (210, 171, 58, 255)
GOLD_L = (249, 231, 147, 255)
WHITE = (255, 255, 255, 255)
WHITE_D = (226, 223, 208, 255)
RED = (213, 52, 44, 255)
RED_D = (163, 32, 32, 255)
PEACH = (242, 162, 184, 255)
PEACH_D = (221, 126, 156, 255)
PEACH_L = (251, 210, 222, 255)
LEAF = (78, 143, 58, 255)
LEAF_D = (51, 104, 42, 255)

pixels = [[None] * SIZE for _ in range(SIZE)]


def put(x, y, color):
    if 0 <= x < SIZE and 0 <= y < SIZE:
        pixels[y][x] = color


def ellipse(cx, cy, rx, ry, color, shade=None):
    for y in range(SIZE):
        for x in range(SIZE):
            dx = (x - cx) / rx
            dy = (y - cy) / ry
            if dx * dx + dy * dy <= 1.0:
                c = color
                if shade is not None and (x - cx) / rx + (y - cy) / ry > 0.55:
                    c = shade
                put(x, y, c)


def straw_ball():
    """Round woven bundle: diagonal weave bands, a soft sheen top-left, dark rim."""
    cx, cy, radius = 13.5, 19.5, 10.6
    for y in range(SIZE):
        for x in range(SIZE):
            d = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5
            if d > radius:
                continue
            if (x + y) % 4 < 2:
                put(x, y, GOLD_D)
            else:
                put(x, y, GOLD)
            sheen = ((x - 9.5) ** 2 + (y - 14.5) ** 2) ** 0.5
            if sheen < 3.2:
                put(x, y, GOLD_L)
            if d > radius - 1.2:
                put(x, y, GOLD_D)


def bow():
    """Golden fan lobes at the top right, closed by a red knot and two ribbon tails."""
    ellipse(25.0, 7.0, 5.2, 4.6, GOLD, GOLD_D)      # upper lobe of the wrap
    ellipse(27.5, 12.5, 4.0, 3.6, GOLD, GOLD_D)     # right lobe
    for i in range(5):                              # ribbon tails falling from the knot
        put(22 + i, 13 + i, RED)
        put(23 + i, 13 + i, RED)
        put(23 + i, 14 + i, RED_D)
    ellipse(21.0, 10.0, 3.4, 2.8, RED, RED_D)       # the knot


def label_and_peach():
    """White diamond label on the front of the bundle, carrying a small peach."""
    cx, cy, half = 11.0, 20.0, 6.0
    for y in range(SIZE):
        for x in range(SIZE):
            d = abs(x - cx) + abs(y - cy)
            if d <= half:
                put(x, y, WHITE)
            elif d <= half + 1.0:
                put(x, y, WHITE_D)
    # peach body with a crease and a leaf
    ellipse(11.5, 20.0, 3.4, 3.0, PEACH, PEACH_D)
    for y in range(17, 21):
        put(12, y, PEACH_D)                          # the side crease
    put(10, 17, PEACH_L)
    put(11, 17, PEACH_L)
    put(8, 19, LEAF)                                 # leaves poking out left
    put(8, 20, LEAF)
    put(9, 21, LEAF_D)
    put(14, 23, LEAF)                                # small leaf bottom right
    put(15, 23, LEAF_D)


def outline():
    """Vanilla-style dark outline: any transparent pixel touching the silhouette."""
    stamps = []
    for y in range(SIZE):
        for x in range(SIZE):
            if pixels[y][x] is not None:
                continue
            for nx, ny in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)):
                if 0 <= nx < SIZE and 0 <= ny < SIZE and pixels[ny][nx] is not None:
                    stamps.append((x, y))
                    break
    for x, y in stamps:
        put(x, y, OUTLINE)


def build():
    straw_ball()
    label_and_peach()
    bow()
    outline()
    image = Image.new('RGBA', (SIZE, SIZE), (0, 0, 0, 0))
    for y in range(SIZE):
        for x in range(SIZE):
            if pixels[y][x] is not None:
                image.putpixel((x, y), pixels[y][x])
    OUT_ICON.parent.mkdir(parents=True, exist_ok=True)
    image.save(OUT_ICON)
    PREVIEW.parent.mkdir(parents=True, exist_ok=True)
    image.resize((SIZE * 8, SIZE * 8), Image.NEAREST).save(PREVIEW)
    print(f"icon -> {OUT_ICON}")


if __name__ == '__main__':
    build()
