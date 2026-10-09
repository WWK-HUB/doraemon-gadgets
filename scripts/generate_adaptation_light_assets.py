"""Builds the 「环境适应」 buff icon from the supplied pixel-art PNG.

The icon is a derivative of the same artwork: tight crop on the opaque bounds, padded to a
square so the shape keeps its proportions, box-filtered down to 18x18 (the size the vanilla
mob-effect atlas expects) with the transparent background kept. Nothing is redrawn.

The adaptation light's item model is built by generate_enlarging_light_model.py together
with the other two lights. They use the checked-in lights_atlas.png surface texture;
this script only builds the effect icon from the original artwork.

Run from any directory with Python 3 and Pillow.
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/doraemon_gadgets'
ARTWORK = '适应灯.png'
TARGET = ASSETS / 'textures/mob_effect/environmental_adaptation.png'


def main():
    from PIL import Image
    artwork = Image.open(ROOT / 'image' / ARTWORK).convert('RGBA')
    bounds = artwork.getchannel('A').point(lambda a: 255 if a > 16 else 0).getbbox()
    lamp = artwork.crop(bounds)
    width, height = lamp.size
    side = max(width, height)
    square = Image.new('RGBA', (side, side), (0, 0, 0, 0))
    square.paste(lamp, ((side - width) // 2, (side - height) // 2))
    TARGET.parent.mkdir(parents=True, exist_ok=True)
    square.resize((18, 18), Image.LANCZOS).save(TARGET)
    print(f'Built {TARGET.relative_to(ROOT)} (18x18, taken from {ARTWORK})')


if __name__ == '__main__':
    main()
