"""A separate 16x8x16 arena; leaves the Take-copter fixture unchanged."""
import gzip, struct
from pathlib import Path
def utf(s):
    b=s.encode();return struct.pack('>H',len(b))+b
def named(kind,name,payload): return bytes([kind])+utf(name)+payload
def integer(n): return struct.pack('>i',n)
def lst(kind,values): return bytes([kind])+integer(len(values))+b''.join(values)
floor=[named(9,'pos',lst(3,[integer(x),integer(0),integer(z)]))+named(3,'state',integer(0))+b'\0' for x in range(16) for z in range(16)]
data=named(10,'',named(3,'DataVersion',integer(3465))+named(9,'size',lst(3,[integer(16),integer(8),integer(16)]))+
    named(9,'palette',lst(10,[named(8,'Name',utf('minecraft:stone'))+b'\0']))+named(9,'blocks',lst(10,floor))+named(9,'entities',lst(10,[]))+b'\0')
p=Path(__file__).resolve().parents[1]/'src/main/resources/data/doraemon_gadgets/structures/door_arena.nbt'
p.write_bytes(gzip.compress(data,mtime=0))
