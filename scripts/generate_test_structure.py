"""Create a small empty vanilla Structure NBT for Forge GameTests (no dependencies)."""
import gzip
import struct
from pathlib import Path

def utf(text):
    data = text.encode('utf-8')
    return struct.pack('>H', len(data)) + data

def named(kind, name, payload):
    return bytes([kind]) + utf(name) + payload

def integer(n):
    return struct.pack('>i', n)

def lst(kind, values):
    return bytes([kind]) + integer(len(values)) + b''.join(values)

floor = []
for x in range(4):
    for z in range(4):
        floor.append(named(9, 'pos', lst(3, [integer(x), integer(0), integer(z)])) + named(3, 'state', integer(0)) + b'\0')
data = named(10, '',
    named(3, 'DataVersion', integer(3465)) +
    named(9, 'size', lst(3, [integer(4), integer(5), integer(4)])) +
    named(9, 'palette', lst(10, [named(8, 'Name', utf('minecraft:stone')) + b'\0'])) +
    named(9, 'blocks', lst(10, floor)) + named(9, 'entities', lst(10, [])) + b'\0')
path = Path(__file__).resolve().parents[1] / 'src/main/resources/data/doraemon_gadgets/structures/empty.nbt'
path.parent.mkdir(parents=True, exist_ok=True)
path.write_bytes(gzip.compress(data, mtime=0))
print(path)

floor = []
for x in range(32):
    for z in range(32):
        floor.append(named(9, 'pos', lst(3, [integer(x), integer(0), integer(z)])) + named(3, 'state', integer(0)) + b'\0')
data = named(10, '',
    named(3, 'DataVersion', integer(3465)) +
    named(9, 'size', lst(3, [integer(32), integer(20), integer(32)])) +
    named(9, 'palette', lst(10, [named(8, 'Name', utf('minecraft:stone')) + b'\0'])) +
    named(9, 'blocks', lst(10, floor)) + named(9, 'entities', lst(10, [])) + b'\0')
path = path.with_name('follow_arena.nbt')
path.write_bytes(gzip.compress(data, mtime=0))
print(path)
