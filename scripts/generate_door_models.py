"""Construct solid geometry with UV regions from the unmodified supplied PNG.
No image processing: the background is excluded by selecting door-only rectangles.
"""
import json
import shutil
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]
A = ROOT / 'src/main/resources/assets/doraemon_gadgets'
def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
def uv(rect):
    x1,y1,x2,y2=rect
    return [x1/1024*16,y1/1536*16,x2/1024*16,y2/1536*16]
parts=[]
def box(lo,hi,rect):
    faces={side:{'texture':'#door','uv':uv((158,260,175,1250))} for side in ['east','west','up','down']}
    faces.update({side:{'texture':'#door','uv':uv(rect)} for side in ['north','south']})
    parts.append({'from':lo,'to':hi,'faces':faces})
box([0,29.9,6],[16,32,10],(108,103,916,174))
box([.8,2,6],[2.8,29.9,10],(145,185,230,1356))
box([13.2,2,6],[15.2,29.9,10],(798,185,880,1356))
box([2.8,2,7],[13.2,29.9,9],(244,189,783,1362))
box([0,0,6],[16,2,10],(104,1378,921,1440))
# A raised gold knob on both faces, sampled from the original knob.
for z in [5.5,9]: box([11.7,13.8,z],[12.8,15.5,z+1.5],(733,775,786,842))
common={'ambientocclusion':True,'textures':{'door':'doraemon_gadgets:block/anywhere_door','particle':'doraemon_gadgets:block/anywhere_door'}}
for half,base in [('lower',0),('upper',16)]:
    out=[]
    for p in parts:
        lo,hi=p['from'],p['to']; low=max(lo[1],base); high=min(hi[1],base+16)
        if high<=low: continue
        faces=json.loads(json.dumps(p['faces']))
        for side in ['north','south','east','west']:
            u1,v1,u2,v2=faces[side]['uv']; span=v2-v1; h=hi[1]-lo[1]
            faces[side]['uv']=[u1,v1+span*(hi[1]-high)/h,u2,v1+span*(hi[1]-low)/h]
        out.append({'from':[lo[0],low-base,lo[2]],'to':[hi[0],high-base,hi[2]],'faces':faces})
    write(A/f'models/block/anywhere_door_{half}.json',{**common,'elements':out})
write(A/'models/block/anywhere_door_whole.json',{**common,'elements':parts})
write(A/'models/item/anywhere_door.json',{'parent':'doraemon_gadgets:block/anywhere_door_whole','display':{
    'gui':{'rotation':[10,25,0],'translation':[0,-3,0],'scale':[.43,.43,.43]},
    'ground':{'translation':[0,2,0],'scale':[.3,.3,.3]},
    'fixed':{'translation':[0,-4,0],'scale':[.5,.5,.5]},
    'firstperson_righthand':{'rotation':[0,35,0],'translation':[0,0,0],'scale':[.4,.4,.4]},
    'firstperson_lefthand':{'rotation':[0,-35,0],'translation':[0,0,0],'scale':[.4,.4,.4]},
    'thirdperson_righthand':{'rotation':[0,90,0],'translation':[0,0,0],'scale':[.35,.35,.35]},
    'thirdperson_lefthand':{'rotation':[0,-90,0],'translation':[0,0,0],'scale':[.35,.35,.35]}}})
write(A/'blockstates/anywhere_door.json',{'variants':{f'facing={d},half={h}':{'model':f'doraemon_gadgets:block/anywhere_door_{h}','y':r}
    for d,r in [('north',0),('east',90),('south',180),('west',270)] for h in ['lower','upper']}})
(A/'textures/block').mkdir(parents=True,exist_ok=True)
shutil.copyfile(ROOT/'image/任意门.png',A/'textures/block/anywhere_door.png')
for lang,name in [('zh_cn','任意门'),('en_us','Anywhere Door')]:
    path=A/f'lang/{lang}.json'; data=json.loads(path.read_text(encoding='utf-8'))
    data['block.doraemon_gadgets.anywhere_door']=name; write(path,data)
print('Generated two-block door with original texture copied byte-for-byte.')
