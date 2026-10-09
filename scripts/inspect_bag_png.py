"""Analysis tool for image/百宝袋.png: opaque bounds, colour samples and the largest
fully opaque rectangle used as the pouch front UV in generate_bag_models.py.
Pure standard library; decodes the PNG manually so no Pillow is required.
Run: python scripts/inspect_bag_png.py
"""
import struct
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PNG = ROOT / 'image' / '百宝袋.png'


def read_png(path):
    raw = path.read_bytes()
    assert raw[:8] == b'\x89PNG\r\n\x1a\n', 'not a PNG'
    pos, idat, header = 8, bytearray(), None
    while pos < len(raw):
        (length,) = struct.unpack('>I', raw[pos:pos + 4])
        kind = raw[pos + 4:pos + 8]
        data = raw[pos + 8:pos + 8 + length]
        pos += 12 + length
        if kind == b'IHDR':
            header = struct.unpack('>IIBBBBB', data)
        elif kind == b'IDAT':
            idat += data
        elif kind == b'IEND':
            break
    width, height, depth, colour, _, _, _ = header
    assert depth == 8, depth
    channels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[colour]
    stride = width * channels
    data = zlib.decompress(bytes(idat))
    rows, previous, at = [], bytearray(stride), 0
    for _ in range(height):
        filt = data[at]
        at += 1
        line = bytearray(data[at:at + stride])
        at += stride
        for i in range(stride):
            a = line[i - channels] if i >= channels else 0
            b = previous[i]
            c = previous[i - channels] if i >= channels else 0
            x = line[i]
            if filt == 1:
                x = (x + a) & 0xFF
            elif filt == 2:
                x = (x + b) & 0xFF
            elif filt == 3:
                x = (x + (a + b) // 2) & 0xFF
            elif filt == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                x = (x + pr) & 0xFF
            line[i] = x
        rows.append(bytes(line))
        previous = line
    return width, height, channels, rows


def main():
    width, height, channels, rows = read_png(PNG)
    print(f'size {width}x{height} channels={channels}')
    min_x, min_y, max_x, max_y = width, height, -1, -1
    for y, row in enumerate(rows):
        for x in range(width):
            if row[x * channels + 3] > 0:
                min_x, min_y = min(min_x, x), min(min_y, y)
                max_x, max_y = max(max_x, x), max(max_y, y)
    print(f'opaque bounds x {min_x}..{max_x}  y {min_y}..{max_y}')
    u = lambda v: round(v / width * 16, 2)
    print(f'as 16ths: x {u(min_x)}..{u(max_x + 1)}  y {u(min_y)}..{u(max_y + 1)}')

    def sample(x, y):
        i = x * channels
        return tuple(rows[y][i:i + 3]) + (rows[y][i + 3],)

    mid_x = (min_x + max_x) // 2
    mid_y = (min_y + max_y) // 2
    print('samples (rgba):')
    for label, x, y in [
        ('top edge', mid_x, min_y + 2),
        ('left edge', min_x + 2, mid_y - 120),
        ('centre', mid_x, mid_y),
        ('centre upper', mid_x, min_y + 60),
        ('lower centre', mid_x, max_y - 40),
        ('right edge', max_x - 2, mid_y - 120),
    ]:
        print(f'  {label:14s} px({x},{y}) uv({u(x)}, {u(y)}) -> {sample(x, y)}')

    # Column colour transitions on the vertical centre line: where the black
    # outline band sits, useful for choosing outline UVs.
    print('vertical scan at centre (uv_y : rgba) every 20px:')
    for y in range(min_y, max_y + 1, 20):
        print(f'  {u(y):6.2f} : {sample(mid_x, y)}')

    spans = []
    for y in range(height):
        row = rows[y]
        lo = hi = None
        for x in range(width):
            if row[x * channels + 3] > 200:
                if lo is None:
                    lo = x
                hi = x
        spans.append((lo, hi))

    best = None
    for y1 in range(min_y, max_y + 1):
        max_lo, min_hi = -1, width
        for y2 in range(y1, max_y + 1):
            lo, hi = spans[y2]
            if lo is None:
                break
            max_lo, min_hi = max(max_lo, lo), min(min_hi, hi)
            area = (min_hi - max_lo + 1) * (y2 - y1 + 1)
            if best is None or area > best[0]:
                best = (area, max_lo, y1, min_hi, y2)
    area, bx1, by1, bx2, by2 = best
    print(f'largest fully opaque rectangle: px x {bx1}..{bx2} y {by1}..{by2} '
          f'({bx2 - bx1 + 1}x{by2 - by1 + 1})')
    print(f'  as 16ths uv [{u(bx1)}, {u(by1)}, {u(bx2 + 1)}, {u(by2 + 1)}]')
    for probe in (470, 520, 560, 620, 700, 800, 900):
        if min_y <= probe <= max_y and spans[probe][0] is not None:
            lo, hi = spans[probe]
            print(f'  y={probe:4d} uv_y={u(probe):6.2f}  opaque x {lo}..{hi} '
                  f'uv_x {u(lo)}..{u(hi + 1)}')


if __name__ == '__main__':
    main()
