"""Builds the 「重力油漆」 item texture and its magenta surface overlay from the supplied artwork.

Item texture: the supplied 重力油漆.png cropped to its opaque bounds, padded to a square so the
bucket and the brush keep their proportions, and box-filtered down to 64x64 (the size the other
pixel-art items in this mod use). Nothing is redrawn.

Overlay texture: a 16x16 magenta paint layer that the world renderer stretches over each painted
block face. Alpha is deliberately uneven (a stronger, darker frame plus a mottled interior) so a
painted face reads clearly while the block texture underneath stays recognisable. The pattern is a
fixed formula rather than a random source, so the texture is reproducible.

Run from any directory with Python 3 and Pillow.
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/doraemon_gadgets'
ARTWORK = '重力油漆.png'
ITEM_TARGET = ASSETS / 'textures/item/gravity_paint.png'
OVERLAY_TARGET = ASSETS / 'textures/block/gravity_paint_overlay.png'


def build_item():
    from PIL import Image
    artwork = Image.open(ROOT / 'image' / ARTWORK).convert('RGBA')
    bounds = artwork.getchannel('A').point(lambda a: 255 if a > 16 else 0).getbbox()
    art = artwork.crop(bounds)
    width, height = art.size
    side = max(width, height)
    square = Image.new('RGBA', (side, side), (0, 0, 0, 0))
    square.paste(art, ((side - width) // 2, (side - height) // 2))
    ITEM_TARGET.parent.mkdir(parents=True, exist_ok=True)
    square.resize((64, 64), Image.BOX).save(ITEM_TARGET)
    print(f'Built {ITEM_TARGET.relative_to(ROOT)} (64x64, taken from {ARTWORK})')


def build_overlay():
    from PIL import Image
    size = 16
    image = Image.new('RGBA', (size, size), (255, 0, 255, 0))
    pixels = image.load()
    for y in range(size):
        for x in range(size):
            if x in (0, size - 1) or y in (0, size - 1):
                # 一圈更浓的边框，让刷过的格子一眼可辨
                pixels[x, y] = (232, 0, 214, 215)
                continue
            noise = (x * 7 + y * 13 + x * y * 3) % 17
            if noise == 0:
                pixels[x, y] = (255, 96, 240, 190)
            elif noise in (5, 11):
                pixels[x, y] = (206, 0, 196, 80)
            else:
                pixels[x, y] = (255, 24, 236, 120 + (noise % 3) * 18)
    OVERLAY_TARGET.parent.mkdir(parents=True, exist_ok=True)
    image.save(OVERLAY_TARGET)
    print(f'Built {OVERLAY_TARGET.relative_to(ROOT)} (16x16 magenta paint overlay)')


if __name__ == '__main__':
    build_item()
    build_overlay()
