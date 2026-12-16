#!/usr/bin/env python3
"""Turns an Android sparse image into a plain one. Copies it as it is if it's plain already."""
import shutil, struct, sys
src, dst = sys.argv[1:3]
with open(src, 'rb') as f, open(dst, 'wb') as o:
    h = f.read(28)
    if struct.unpack('<I', h[:4])[0] != 0xED26FF3A:
        f.seek(0); shutil.copyfileobj(f, o, 1 << 20); sys.exit()
    _, _, _, hs, cs, block, blocks, chunks, _ = struct.unpack('<IHHHHIIII', h); f.seek(hs)
    for _ in range(chunks):
        c = f.read(cs); kind, _, n, total = struct.unpack('<HHII', c[:12]); size = n * block
        if kind == 0xCAC1:
            left = size
            while left: b = f.read(min(left, 1 << 20)); assert b, 'image ends early'; o.write(b); left -= len(b)
        elif kind == 0xCAC2:
            v = f.read(4)
            if v == b'\0' * 4: o.seek(size, 1)
            else: o.write(v * (size // 4))
        elif kind == 0xCAC3: o.seek(size, 1)
        else: f.seek(total - cs, 1)
    o.truncate(blocks * block)
