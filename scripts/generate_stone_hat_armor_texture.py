"""Builds the stone hat's worn-shell texture (64x48) for the ModelPart helmet shell.

Layout matches the three dome boxes declared in StoneHatHeadLayer:
  cap  (9x2x9)  texOffs(0,0)   top(9,0)-(18,9) bottom(18,0)-(27,9) sides(0,9)-(36,11)
  mid  (10x3x10) texOffs(0,16) top(10,16)-(20,26) bottom(20,16)-(30,26) sides(0,26)-(40,29)
  band (11x2x11) texOffs(0,32) top(11,32)-(22,43) bottom(22,32)-(33,43) sides(0,43)-(44,45)

The look follows image/石头帽.png: speckled grey stone with a dark teal base band.
Run from any directory with Python 3 and Pillow.
"""
import random
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'src/main/resources/assets/doraemon_gadgets/textures/entity/stone_hat.png'

W, H = 64, 48
BASE = (154, 154, 158, 255)
DARK = (122, 122, 128, 255)
LIGHT = (186, 186, 190, 255)
OUTLINE = (86, 86, 92, 255)
TEAL = (38, 92, 92, 255)
TEAL_DARK = (26, 66, 68, 255)

REGIONS = [
    (0, 0, 32, 10),     # cap: top+bottom+sides row (8x2x8)
    (0, 16, 36, 28),    # mid: top+bottom+sides row (9x3x9)
    (0, 32, 40, 44),    # band: top+bottom+sides row (10x1x10)
]
BAND_SIDES = (0, 42, 40, 44)   # the visible teal base band of the dome

rng = random.Random(20260926)
image = Image.new('RGBA', (W, H), (0, 0, 0, 0))
pixels = image.load()


def speckle(x, y):
    roll = rng.random()
    if roll < 0.18:
        return DARK
    if roll < 0.36:
        return LIGHT
    if roll < 0.44:
        return OUTLINE
    return BASE


for (x0, y0, x1, y1) in REGIONS:
    for y in range(y0, y1):
        for x in range(x0, x1):
            pixels[x, y] = speckle(x, y)

# 越靠下的行越暗一点，让圆顶有体积感
for (x0, y0, x1, y1) in REGIONS:
    for y in range(y0, y1):
        shade = (y - y0) / max(1, (y1 - y0))
        if shade > 0.6:
            for x in range(x0, x1):
                r, g, b, a = pixels[x, y]
                if a > 0 and (r, g, b) != TEAL:
                    k = 0.88
                    pixels[x, y] = (int(r * k), int(g * k), int(b * k), a)

# 青色底圈（band 盒的四个侧面）
for (x0, y0, x1, y1) in [BAND_SIDES]:
    for y in range(y0, y1):
        for x in range(x0, x1):
            pixels[x, y] = TEAL if (x + y) % 7 < 6 else TEAL_DARK

OUT.parent.mkdir(parents=True, exist_ok=True)
image.save(OUT)
print(f"armor shell texture -> {OUT}")
