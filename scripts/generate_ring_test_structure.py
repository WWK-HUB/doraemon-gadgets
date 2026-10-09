"""Bounded 28x12x14 arena for 16/17 block tunnel thickness tests."""
import gzip
from pathlib import Path
from generate_door_test_structure import named, integer, lst, utf
floor=[named(9,'pos',lst(3,[integer(x),integer(0),integer(z)]))+named(3,'state',integer(0))+b'\0' for x in range(28) for z in range(14)]
data=named(10,'',named(3,'DataVersion',integer(3465))+named(9,'size',lst(3,[integer(28),integer(12),integer(14)]))+
    named(9,'palette',lst(10,[named(8,'Name',utf('minecraft:stone'))+b'\0']))+named(9,'blocks',lst(10,floor))+named(9,'entities',lst(10,[]))+b'\0')
(Path(__file__).resolve().parents[1]/'src/main/resources/data/doraemon_gadgets/structures/ring_arena.nbt').write_bytes(gzip.compress(data,mtime=0))
# Separate long corridor only for configured 100/101 block boundary tests.
long_floor=[named(9,'pos',lst(3,[integer(x),integer(0),integer(z)]))+named(3,'state',integer(0))+b'\0' for x in range(112) for z in range(14)]
long_data=named(10,'',named(3,'DataVersion',integer(3465))+named(9,'size',lst(3,[integer(112),integer(12),integer(14)]))+
    named(9,'palette',lst(10,[named(8,'Name',utf('minecraft:stone'))+b'\0']))+named(9,'blocks',lst(10,long_floor))+named(9,'entities',lst(10,[]))+b'\0')
(Path(__file__).resolve().parents[1]/'src/main/resources/data/doraemon_gadgets/structures/ring_long.nbt').write_bytes(gzip.compress(long_data,mtime=0))
