"""One geometry definition, reused as static item and animated base/rotor meshes.
The original supplied PNG is copied byte-for-byte; UVs sample its pixel colors.
Run from any directory with Python 3. No image editing or dependencies required.
"""
import json
import shutil
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/doraemon_gadgets'

def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

# UVs in 0..16 coordinates on the user's 1280px image; gold, amber, cream.
GOLD = [7.65, 6.0, 7.78, 8.0]
AMBER = [8.02, 6.0, 8.12, 8.0]
CREAM = [2.3, 4.3, 4.8, 4.65]
BRIGHT = [3.3, 3.45, 5.6, 3.65]

def box(lo, hi, uv=GOLD, top=None):
    return {'from': lo, 'to': hi, 'faces': {
        face: {'texture': '#body', 'uv': (top or uv) if face == 'up' else (AMBER if face in ('east', 'south') and uv == GOLD else uv)}
        for face in ('north', 'south', 'east', 'west', 'up', 'down')}}

# 5/16 block wide and 4.25/16 high, matching the supplied tall shaft and domed foot.
base = [
    box([7, 0, 7], [9, .25, 9]),
    box([7.2, .25, 7.2], [8.8, .55, 8.8]),
    box([7.5, .55, 7.5], [8.5, .85, 8.5]),
    box([7.84, .85, 7.84], [8.16, 3.6, 8.16]),
    box([7.65, 3.5, 7.65], [8.35, 3.75, 8.35]),
]
rotor = [
    box([5.5, 3.7, 7.65], [7.7, 3.85, 8.35], CREAM, BRIGHT),
    box([8.3, 3.7, 7.65], [10.5, 3.85, 8.35], CREAM, BRIGHT),
    box([7.7, 3.7, 7.7], [8.3, 4.05, 8.3]),
    box([7.8, 4.05, 7.8], [8.2, 4.25, 8.2]),
]
common = {'ambientocclusion': False, 'textures': {'body': 'doraemon_gadgets:item/take_copter', 'particle': 'doraemon_gadgets:item/take_copter'}}
for name, elements in [('base', base), ('rotor', rotor), ('whole', base + rotor)]:
    write(ASSETS / f'models/block/take_copter_{name}.json', {**common, 'elements': elements})
write(ASSETS / 'models/item/take_copter.json', {
    'parent': 'doraemon_gadgets:block/take_copter_whole',
    'display': {
        'gui': {'rotation': [22, 35, 0], 'translation': [0, 13.5, 0], 'scale': [2.5, 2.5, 2.5]},
        'ground': {'translation': [0, 8, 0], 'scale': [1.5, 1.5, 1.5]},
        'fixed': {'translation': [0, 14.5, 0], 'scale': [2.5, 2.5, 2.5]},
        'thirdperson_righthand': {'rotation': [0, 90, 0], 'translation': [0, 4, 0], 'scale': [1.5, 1.5, 1.5]},
        'thirdperson_lefthand': {'rotation': [0, -90, 0], 'translation': [0, 4, 0], 'scale': [1.5, 1.5, 1.5]},
        'firstperson_righthand': {'rotation': [0, 20, 0], 'translation': [1, 5, 0], 'scale': [2, 2, 2]},
        'firstperson_lefthand': {'rotation': [0, -20, 0], 'translation': [1, 5, 0], 'scale': [2, 2, 2]},
        'head': {'scale': [0, 0, 0]},
    }})
write(ASSETS / 'blockstates/take_copter.json', {'variants': {
    f'facing={direction}': {'model': 'doraemon_gadgets:block/take_copter_whole', 'y': angle}
    for direction, angle in [('north', 0), ('east', 90), ('south', 180), ('west', 270)]}})
texture = ASSETS / 'textures/item/take_copter.png'
texture.parent.mkdir(parents=True, exist_ok=True)
shutil.copyfile(ROOT / 'image/竹蜻蜓.png', texture)
print('Generated shared models; copied original texture unchanged.')
