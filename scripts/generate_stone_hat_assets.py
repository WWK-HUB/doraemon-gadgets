"""Builds the stone hat's icon, worn model and textures from image/石头帽.png.

The artwork is a speckled stone dome with a dark teal base band, drawn on a white background,
so the palette is sampled from it by colour family (lit / mid / shadowed stone, the teal band,
the outline) instead of by hand.

Vanilla helmets are: a flat 16x16 sprite as the item icon, and a shell around the head cube
when worn. This script follows both:
  * textures/item/stone_hat.png   16x16 helmet sprite (dome, teal rim, face opening)
  * textures/entity/stone_hat.png cells for the worn shell, front cells carry a transparent
                                  face opening so the player's face shows through
  * models/block/stone_hat.json   worn shell: a stepped dome hugging the head cube, i.e. the
                                  model's 0..16 box holds the head at x/z 4..12 and y 0..8,
                                  its north face (-z, vanilla's "front") carries the opening
  * models/item/stone_hat.json    vanilla helmet style: item/generated + layer0

Run from any directory with Python 3 and Pillow.
"""
import json
import math
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/doraemon_gadgets'
ARTWORK = '石头帽.png'

# The head cube sits at x/z 4..12, y 0..8 in this model space; y 0 is the chin, y 8 the crown
# of the head, so the shell wraps the vanilla head exactly (0.8 units of clearance).
FACE_OPENING = {'z': (6.0, 10.0), 'y': (1.2, 6.4)}   # the visible face, in model units

# The cap is a real hemisphere: straight walls up to WALL_TOP, then the radius follows a circle
# of BASE_RADIUS, so the steps shrink towards the top and the crown stays wide instead of
# tapering to a point. Each band is as wide as the circle at the top of that band.
BASE_RADIUS = 4.8
WALL_TOP = 4.0
SHELL_TOP = WALL_TOP + BASE_RADIUS
BAND_EDGES = [0.0, 1.2, 2.6, 4.0, 5.2, 6.2, 7.0, 7.6, 8.1, 8.5, SHELL_TOP]
APEX_HALF_WIDTH = 1.2


def half_width(top):
    if top <= WALL_TOP:
        return BASE_RADIUS
    radius = math.sqrt(max(0.0, BASE_RADIUS ** 2 - (top - WALL_TOP) ** 2))
    return max(APEX_HALF_WIDTH, radius)


def shell():
    """(from, to, material, face overrides) per band, bottom up."""
    bands = []
    for index, (bottom, top) in enumerate(zip(BAND_EDGES, BAND_EDGES[1:])):
        width = half_width(top)
        opens = FACE_OPENING['y'][0] < top and bottom < FACE_OPENING['y'][1]
        bands.append(([8 - width, bottom, 8 - width], [8 + width, top, 8 + width],
                      'rim' if index == 0 else 'stone', {'north': 'opening'} if opens else {}))
    return bands


FACE_TONE = {'up': 'light', 'north': 'mid', 'south': 'mid', 'east': 'dark', 'west': 'dark', 'down': 'dark'}
# Front cells: bands fully inside the opening window share one cell, the band the window ends
# in needs its own partial one.
CELLS = [('stone', 'light'), ('stone', 'mid'), ('stone', 'dark'),
         ('rim', 'light'), ('rim', 'mid'), ('rim', 'dark'),
         ('opening', 'full'), ('opening', 'partial')]
TONE_FACTOR = {'light': 1.08, 'mid': 1.0, 'dark': 0.85}


def sample_palette():
    """Lit / mid / shadowed stone, the teal rim band and the outline, taken from the artwork."""
    from PIL import Image
    image = Image.open(ROOT / 'image' / ARTWORK).convert('RGB')
    pixels = list(image.getdata())
    stone = [p for p in pixels if abs(p[0] - p[1]) < 14 and abs(p[1] - p[2]) < 14 and 90 < p[0] < 235]
    teal = [p for p in pixels if p[2] > p[0] + 20 and p[1] > p[0] + 15 and p[0] < 120]
    dark = sorted(pixels, key=lambda p: sum(p))[:max(1, len(pixels) // 40)]
    stone.sort(key=lambda p: sum(p))

    def mean(group, lo, hi):
        part = group[int(len(group) * lo):max(int(len(group) * hi), int(len(group) * lo) + 1)]
        return tuple(round(sum(p[i] for p in part) / len(part)) for i in range(3))

    return {
        'light': mean(stone, 0.86, 0.99),
        'mid': mean(stone, 0.45, 0.60),
        'dark': mean(stone, 0.06, 0.18),
        'rim': mean(teal, 0.4, 0.6) if teal else (44, 82, 90),
        'outline': mean(dark, 0.3, 0.7),
    }


def tone(palette, name):
    return {'light': None, 'mid': None, 'dark': None, 'rim': None}[name] or palette[
        {'light': 'light', 'mid': 'mid', 'dark': 'dark', 'rim': 'rim'}[name]]


def shade(rgb, factor):
    return tuple(max(0, min(255, round(c * factor))) for c in rgb)


def speckle(draw, rgb, patch, count, seed):
    """A few darker pixels, matching the artwork's speckled stone."""
    state = seed
    for _ in range(count):
        state = (state * 1103515245 + 12345) & 0x7FFFFFFF
        x = (state >> 7) % 14 + 1
        state = (state * 1103515245 + 12345) & 0x7FFFFFFF
        y = (state >> 7) % 14 + 1
        draw.point((x, y), fill=shade(rgb, 0.86) + (255,))


def tile(rgb, outline, seed):
    from PIL import Image, ImageDraw
    image = Image.new('RGBA', (16, 16), rgb + (255,))
    draw = ImageDraw.Draw(image)
    draw.rectangle([0, 0, 15, 15], outline=outline + (255,))
    draw.line([1, 1, 14, 1], fill=shade(rgb, 1.08) + (255,))
    draw.line([1, 14, 14, 14], fill=shade(rgb, 0.92) + (255,))
    speckle(draw, rgb, None, 6, seed)
    return image


def opening_row_range(element, full):
    """Rows of the front cell that the face opening covers for this band."""
    if full:
        return 0, 16
    low, high = element[0][1], element[1][1]
    first = int((FACE_OPENING['y'][0] - low) / (high - low) * 16)
    last = int((FACE_OPENING['y'][1] - low) / (high - low) * 16)
    return max(0, first), min(16, last)


def opening_tile(element, palette, seed, full):
    """Front cell of a shell band: stone with the transparent face opening cut into it."""
    from PIL import Image, ImageDraw
    stone = palette['mid']
    image = tile(stone, palette['outline'], seed)
    draw = ImageDraw.Draw(image)
    width = element[1][0] - element[0][0]
    columns = sorted((int((FACE_OPENING['z'][0] - element[0][0]) / width * 16),
                      int((FACE_OPENING['z'][1] - element[0][0]) / width * 16)))
    rows = opening_row_range(element, full)
    if rows[1] <= rows[0]:
        return image
    top = max(rows[0], 1) if full else rows[0]
    draw.rectangle([columns[0] - 1, top - 1, columns[1], rows[1]], fill=shade(stone, 0.6) + (255,))
    draw.rectangle([columns[0], top, columns[1] - 1, rows[1] - 1], fill=(0, 0, 0, 0))
    return image


def build_entity_texture(palette):
    from PIL import Image
    texture = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
    bands = shell()
    open_bands = [band for band in bands if band[3]]
    for index, (material, tone_name) in enumerate(CELLS):
        if material == 'opening':
            full = tone_name == 'full'
            band = next((band for band in open_bands
                         if full == (opening_row_range(band, True) == (0, 16))), None)
            band = band or open_bands[-1]
            image = opening_tile(band, palette, 7 + index, full)
        elif material == 'rim':
            image = tile(shade(palette['rim'], TONE_FACTOR[tone_name]), palette['outline'], 3 + index)
        else:
            image = tile(palette[tone_name], palette['outline'], 3 + index)
        texture.paste(image, ((index % 4) * 16, (index // 4) * 16))
    target = ASSETS / 'textures/entity/stone_hat.png'
    target.parent.mkdir(parents=True, exist_ok=True)
    texture.save(target)
    print(f'Built {target.relative_to(ROOT)}')


def build_icon(palette):
    """16x16 helmet sprite, following the vanilla helmet icons' pixel structure: a domed top,
    a band across its base, a large dark face opening framed by the two side edges and two
    bottom feet - drawn in the artwork's stone / teal palette.

    Legend: O outline, H lit stone, m stone, d shadowed stone, R the artwork's teal band,
    X the shadowed face opening, . transparent.
    """
    from PIL import Image
    palette = {**palette, 'H': shade(palette['mid'], 1.07), 'm': palette['mid'],
               'd': shade(palette['dark'], 0.97), 'R': palette['rim'],
               'X': shade(palette['rim'], 0.30), 'O': palette['outline']}
    rows = [
        "................",
        "................",
        ".....OOOOOO.....",
        "....OHHHHHdO....",
        "...OHHHHmmmdO...",
        "...OHHmmmmmdO...",
        "...OHmmmmmmdO...",
        "...OHmmmmmmdO...",
        "...ORRRRRRRRO...",
        "...ORXXXXXXRO...",
        "...ORXXXXXXRO...",
        "...ORXXXXXXRO...",
        "....OO....OO....",
        "................",
        "................",
        "................",
    ]
    icon = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, key in enumerate(row):
            if key != '.':
                icon.putpixel((x, y), palette[key] + (255,))
    # a few darker speckles on the dome, like the artwork's stone
    state = 20240925
    for _ in range(10):
        state = (state * 1103515245 + 12345) & 0x7FFFFFFF
        x = (state >> 9) % 9 + 4
        state = (state * 1103515245 + 12345) & 0x7FFFFFFF
        y = (state >> 9) % 4 + 4
        if rows[y][x] in 'Hm':
            icon.putpixel((x, y), palette['d'] + (255,))
    target = ASSETS / 'textures/item/stone_hat.png'
    icon.save(target)
    print(f'Built {target.relative_to(ROOT)}')


def build_models():
    order = {key: index for index, key in enumerate(CELLS)}
    bands = shell()

    def uv(band, material, face):
        if material == 'opening':
            key = ('opening', 'full' if opening_row_range(band, True) == (0, 16) else 'partial')
        elif material == 'rim':
            key = ('rim', FACE_TONE[face])
        else:
            key = (material, FACE_TONE[face])
        index = order[key]
        return [index % 4 * 4, index // 4 * 4, index % 4 * 4 + 4, index // 4 * 4 + 4]

    elements = []
    for lo, hi, material, overrides in bands:
        band = (lo, hi, material, overrides)
        faces = {}
        for face in ('north', 'south', 'east', 'west', 'up', 'down'):
            faces[face] = {'texture': '#body', 'uv': uv(band, overrides.get(face, material), face)}
        elements.append({'from': lo, 'to': hi, 'faces': faces})
    worn = {
        'ambientocclusion': False,
        'textures': {'body': 'doraemon_gadgets:entity/stone_hat',
                     'particle': 'doraemon_gadgets:entity/stone_hat'},
        'elements': elements,
    }
    (ASSETS / 'models/block/stone_hat.json').write_text(
        json.dumps(worn, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('Wrote ' + str((ASSETS / 'models/block/stone_hat.json').relative_to(ROOT)))
    # Vanilla helmets are flat sprites, so the item model is item/generated + layer0.
    item = {'parent': 'minecraft:item/generated',
            'textures': {'layer0': 'doraemon_gadgets:item/stone_hat'}}
    (ASSETS / 'models/item/stone_hat.json').write_text(
        json.dumps(item, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('Wrote ' + str((ASSETS / 'models/item/stone_hat.json').relative_to(ROOT)))


def main():
    palette = sample_palette()
    print('palette from artwork: ' + ', '.join(f'{k}={v}' for k, v in palette.items()))
    build_icon(palette)
    build_entity_texture(palette)
    build_models()


if __name__ == '__main__':
    main()
