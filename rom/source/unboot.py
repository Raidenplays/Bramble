#!/usr/bin/env python3
"""Takes the kernel, its config, the dtb and recovery_dtbo out of a version 2 boot image, for the build to check against."""
import gzip, os, struct, sys, zlib
src, out = sys.argv[1:3]
b = open(src, 'rb').read()
assert b[:8] == b'ANDROID!', 'not a boot image'
kernel, _, ramdisk, _, second, _, _, page, version = struct.unpack('<9I', b[8:44]); assert version == 2, version
dtbo, off = struct.unpack('<IQ', b[1632:1644]); dtb = struct.unpack('<I', b[1648:1652])[0]
up = lambda n: (n + page - 1) // page * page
at = page; parts = {}
for name, size in (('kernel', kernel), ('ramdisk', ramdisk), ('second', second), ('dtbo', dtbo), ('dtb', dtb)):
    parts[name] = b[at:at + size]; assert len(parts[name]) == size; at += up(size)
raw = zlib.decompressobj(31).decompress(parts['kernel'])
s = raw.find(b'IKCFG_ST'); assert s > 0, 'kernel has no config inside'
conf = zlib.decompressobj(31).decompress(raw[s + 8:]); assert b'CONFIG_ARM64=y\n' in conf
os.makedirs(os.path.join(out, 'dtb'), exist_ok=True)
for n, d in (('kernel', parts['kernel']), ('engineering.config', conf), ('dtb/board.dtb', parts['dtb']), ('recovery_dtbo.img', parts['dtbo'])):
    open(os.path.join(out, n), 'wb').write(d); print(f'  {n}: {len(d)} bytes')
