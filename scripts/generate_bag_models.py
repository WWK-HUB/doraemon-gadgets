"""Bag pouch geometry: one model shared by the item icon and the worn chest layer.
The original supplied PNG is copied byte-for-byte; UVs sample its pixel colours.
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


# UVs in 0..16 coordinates on the user's 1254x1254 image. The body rectangle is the
# largest fully opaque region and keeps the black opening line at its top edge.
BODY = [4.05, 5.8, 11.95, 9.6]
PLAIN = [7.4, 8.3, 8.5, 9.2]


def box(lo, hi, uv=PLAIN, front=PLAIN):
    return {'from': lo, 'to': hi, 'faces': {
        face: {'texture': '#body', 'uv': front if face == 'south' else uv}
        for face in ('north', 'south', 'east', 'west', 'up', 'down')}}


# Centred on the model origin so the item renderer and the worn layer agree; 7/16 wide,
# 6/16 tall, with a wider rim on top reading as the pouch opening.
pouch = [
    box([4.5, 5.5, 7.25], [11.5, 10.5, 8.75], PLAIN, BODY),
    box([4.2, 10.5, 7.1], [11.8, 11.5, 8.9]),
]
common = {
    'ambientocclusion': False,
    'textures': {'body': 'doraemon_gadgets:item/bag', 'particle': 'doraemon_gadgets:item/bag'},
}
write(ASSETS / 'models/block/bag_pouch.json', {**common, 'elements': pouch})
write(ASSETS / 'models/item/bag.json', {
    'parent': 'doraemon_gadgets:block/bag_pouch',
    'display': {
        'gui': {'rotation': [22, 35, 0], 'translation': [0, 0, 0], 'scale': [1.4, 1.4, 1.4]},
        'ground': {'translation': [0, 3, 0], 'scale': [1, 1, 1]},
        'fixed': {'rotation': [0, 90, 0], 'translation': [0, 3, 0], 'scale': [1.2, 1.2, 1.2]},
        'thirdperson_righthand': {'rotation': [0, -90, 0], 'translation': [0, 5, 0], 'scale': [1.1, 1.1, 1.1]},
        'thirdperson_lefthand': {'rotation': [0, 90, 0], 'translation': [0, 5, 0], 'scale': [1.1, 1.1, 1.1]},
        'firstperson_righthand': {'rotation': [0, -90, 0], 'translation': [0, 4, 0], 'scale': [1.2, 1.2, 1.2]},
        'firstperson_lefthand': {'rotation': [0, 90, 0], 'translation': [0, 4, 0], 'scale': [1.2, 1.2, 1.2]},
    }})
texture = ASSETS / 'textures/item/bag.png'
texture.parent.mkdir(parents=True, exist_ok=True)
shutil.copyfile(ROOT / 'image/百宝袋.png', texture)
print('Generated shared bag models; copied original texture unchanged.')
