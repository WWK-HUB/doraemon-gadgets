"""Build an open, stepped barrel with UVs from the supplied pixel-art texture."""
from pathlib import Path
import json
import math
import shutil

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/doraemon_gadgets'
texture = ASSETS / 'textures/item/air_cannon.png'
texture.parent.mkdir(parents=True, exist_ok=True)
shutil.copyfile(ROOT / 'image/空气炮.png', texture)
elements = []
# Sample blue metal, pale rim and dark bore patches of the original 1280px image.
body_uv = [10.6, 9.9, 11.0, 10.3]
rim_uv = [6.0, 4.0, 6.4, 4.4]
bore_uv = [6.6, 6.3, 7.0, 6.7]

def box(lo, hi, uv):
    elements.append({'from': lo, 'to': hi, 'faces': {
        face: {'uv': uv, 'texture': '#metal'} for face in ['north', 'south', 'east', 'west', 'up', 'down']}})

# Ring of half-pixel square columns: both ends stay open, enclosing the hand.
for x in range(-9, 9):
    for z in range(-9, 9):
        r = math.hypot((x + .5) / 2, (z + .5) / 2)
        if 3.05 <= r <= 4.2:
            lo, hi = [8 + x / 2, 7, 8 + z / 2], [8 + (x + 1) / 2, 17, 8 + (z + 1) / 2]
            box(lo, hi, bore_uv if r < 3.45 else body_uv)
            box([lo[0], 16.5, lo[2]], [hi[0], 17.5, hi[2]], rim_uv)
            box([lo[0], 6.5, lo[2]], [hi[0], 7.3, hi[2]], rim_uv)
# Small sight, matching the supplied barrel silhouette. Local -Z is arm top.
box([7.5, 14.2, 3.0], [8.5, 16.4, 4.1], body_uv)
model = {'ambientocclusion': False, 'textures': {'metal': 'doraemon_gadgets:item/air_cannon',
         'particle': 'doraemon_gadgets:item/air_cannon'}, 'elements': elements}
folder = ASSETS / 'models/item'
(folder / 'air_cannon_body.json').write_text(json.dumps(model, ensure_ascii=False, separators=(',', ':')) + '\n', encoding='utf-8')
item = {'parent': 'builtin/entity', 'textures': {'particle': 'doraemon_gadgets:item/air_cannon'}, 'display': {
    'gui': {'rotation': [65, 25, 0], 'translation': [0, 0, 0], 'scale': [.9, .9, .9]},
    'ground': {'rotation': [90, 0, 0], 'translation': [0, 3, 0], 'scale': [.6, .6, .6]},
    'fixed': {'rotation': [90, 0, 0], 'translation': [0, 0, 0], 'scale': [.8, .8, .8]}}}
(folder / 'air_cannon.json').write_text(json.dumps(item, indent=2) + '\n', encoding='utf-8')
