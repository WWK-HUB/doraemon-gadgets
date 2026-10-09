"""Pixel-stepped annulus, diameter 1 block; UV colors from the unchanged user artwork.
Only constructs model JSON and copies the original PNG. No source image modification.
"""
import json
import shutil
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]
A = ROOT / 'src/main/resources/assets/doraemon_gadgets'

def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

parts = []
# 64 pixel diameter; stepped outline reflects the supplied pixel art.
unit = 16 / 64
for y in range(-32, 32):
    for x in range(-32, 32):
        radius = ((x+.5)**2 + (y+.5)**2)**.5
        if not 29.1 <= radius <= 32:
            continue
        # Source pixels: pale highlight, main yellow, darker golden edge.
        sample = (600, 145) if radius > 31 else ((620, 202) if radius < 30 else (600, 177))
        u, v = sample
        uv = [u/1254*16, v/1254*16, (u+2)/1254*16, (v+2)/1254*16]
        side_uv = [620/1254*16, 202/1254*16, 622/1254*16, 204/1254*16]
        parts.append({'from': [8+x*unit, 8+y*unit, 8], 'to': [8+(x+1)*unit, 8+(y+1)*unit, 9.2],
                      'faces': {face: {'texture': '#ring', 'uv': uv if face in ['north','south'] else side_uv}
                                for face in ['north','south','east','west','up','down']}})
write(A/'models/block/through_ring_whole.json', {'ambientocclusion': False,
    'textures': {'ring':'doraemon_gadgets:block/through_ring','particle':'doraemon_gadgets:block/through_ring'}, 'elements': parts})
write(A/'models/item/through_ring.json', {'parent':'doraemon_gadgets:block/through_ring_whole', 'display': {
    'gui': {'rotation':[10,20,0], 'scale':[.85,.85,.85]},
    'ground': {'translation':[0,3,0], 'scale':[.35,.35,.35]},
    'fixed': {'scale':[.7,.7,.7]},
    'firstperson_righthand': {'rotation':[0,25,0], 'translation':[0,0,0], 'scale':[.5,.5,.5]},
    'firstperson_lefthand': {'rotation':[0,-25,0], 'scale':[.5,.5,.5]},
    'thirdperson_righthand': {'rotation':[0,90,0], 'scale':[.4,.4,.4]},
    'thirdperson_lefthand': {'rotation':[0,-90,0], 'scale':[.4,.4,.4]}}})
(A/'textures/block').mkdir(parents=True, exist_ok=True)
shutil.copyfile(ROOT/'image/穿透环.png', A/'textures/block/through_ring.png')

translations = {
 'zh_cn': {
  'item.doraemon_gadgets.through_ring':'穿透环', 'entity.doraemon_gadgets.ring_endpoint':'穿透环端点',
  'placement':'请对墙面或地面放置穿透环。', 'blocked':'穿透环出口被阻挡。',
  'bedrock':'基岩阻断了穿透环。', 'bounds':'穿透环无法通向世界边界外。',
  'unloaded':'穿透路径区块尚未加载，请靠近后重试。', 'distance':'墙体厚度超过当前穿透环设置，或范围内没有安全出口。',
  'overlap':'穿透环与已有通道重叠，请换一个位置。'},
 'en_us': {
  'item.doraemon_gadgets.through_ring':'Through Ring', 'entity.doraemon_gadgets.ring_endpoint':'Through Ring Endpoint',
  'placement':'Place the ring on a wall or floor.', 'blocked':'The through ring exit is blocked.',
  'bedrock':'Bedrock blocks the through ring.', 'bounds':'The tunnel cannot leave the world bounds.',
  'unloaded':'Tunnel chunks are not loaded. Move closer and retry.', 'distance':'The wall exceeds this ring\'s depth setting, or no safe exit exists within it.',
  'overlap':'This ring overlaps an existing tunnel.'}}
for lang, values in translations.items():
    file = A/f'lang/{lang}.json'
    data = json.loads(file.read_text(encoding='utf-8-sig'))
    data.update({key if '.' in key else f'message.doraemon_gadgets.ring.{key}': value for key,value in values.items()})
    write(file,data)
