#!/usr/bin/env python3
"""Makes one signed file that updates a Titan Pocket already on BrambleOS, from the Updates app or from recovery.

    ota.py --system system.img --product product.img --recovery recovery.img --updater updater --key releasekey --version 1.1 --date 1766000000 OUT.zip

It replaces system, product and recovery. The kernel, vendor and your files are left alone. Recovery only installs it if it's
signed with the key the phone's own BrambleOS was made with. The commands inside are the ones Android's own tools write.
"""
import argparse, hashlib, json, os, pathlib, struct, subprocess, sys, tempfile, zipfile
BLOCK = 4096
DEVICE = 'titan_pocket'

def chunks(path):
    """Every part of an image as (first block, blocks, data). Data is None for blocks that don't matter, or b'' for zeros."""
    f = open(path, 'rb'); head = f.read(28); magic, major, _, fh, ch, bs, total, n, _ = struct.unpack('<I4H4I', head)
    if magic != 0xED26FF3A:  # not sparse
        size = os.path.getsize(path); assert size % BLOCK == 0, path; f.seek(0)
        yield 'total', size // BLOCK, None
        for b in range(0, size // BLOCK, 1024): d = f.read(1024 * BLOCK); yield b, len(d) // BLOCK, (d if d.strip(b'\0') else b'')
        return
    assert major == 1 and bs == BLOCK, 'unknown sparse image'
    f.seek(fh); yield 'total', total, None; at = 0
    for _ in range(n):
        kind, _, blocks, size = struct.unpack('<2H2I', f.read(12)); f.seek(ch - 12, 1); body = size - ch
        if kind == 0xCAC1:
            assert body == blocks * BLOCK
            for b in range(0, blocks, 1024): m = min(1024, blocks - b); d = f.read(m * BLOCK); assert len(d) == m * BLOCK, 'image is cut short'; yield at + b, m, d
        elif kind == 0xCAC2:
            v = f.read(4)
            if v == b'\0' * 4: yield at, blocks, b''
            else:
                for b in range(0, blocks, 1024): m = min(1024, blocks - b); yield at + b, m, v * (m * BLOCK // 4)
        elif kind == 0xCAC3: yield at, blocks, None
        else: assert kind == 0xCAC4, hex(kind); f.read(body); continue
        at += blocks
    assert at == total, 'image is cut short'

def partition(name, path, work, quality):
    """The image as a list of writes and one compressed stream of what to write. Returns its size in bytes."""
    parts = chunks(path); _, total, _ = next(parts); cmds = []; wrote = 0
    out = work / f'{name}.new.dat.br'; br = subprocess.Popen(['brotli', '-c', f'--quality={quality}', '--lgwin=24', '-'], stdin=subprocess.PIPE, stdout=open(out, 'wb'))
    for at, n, d in parts:
        if d is None: continue
        kind = 'new' if d else 'zero'
        if d: br.stdin.write(d)
        wrote += n
        # Joined up into pieces of at most 16 MB, so the bar moves and a lost battery loses little.
        if cmds and cmds[-1][0] == kind and cmds[-1][2] == at and at + n - cmds[-1][1] <= 4096: cmds[-1][2] = at + n
        else: cmds.append([kind, at, at + n])
    br.stdin.close(); assert br.wait() == 0, 'brotli failed'
    (work / f'{name}.transfer.list').write_text('\n'.join(['4', str(wrote), '0', '0'] + [f'{k} 2,{a},{b}' for k, a, b in cmds]) + '\n')
    (work / f'{name}.patch.dat').write_bytes(b''); print(f'  {name}: {total * BLOCK >> 20} MB, {os.path.getsize(out) >> 20} MB packed'); return total * BLOCK

def script(version, sizes):
    s = [f'getprop("ro.product.device") == "{DEVICE}" || abort("E3004: This update is for the Titan Pocket.");',
         f'ui_print("Installing BrambleOS {version}");',
         'assert(update_dynamic_partitions(package_extract_file("dynamic_partitions_op_list")));']
    for (p, _), share in zip(sizes, ('0.7', '0.25')):
        s += [f'ui_print("Writing {p}");', f'show_progress({share}, 0);',
              f'block_image_update(map_partition("{p}"), package_extract_file("{p}.transfer.list"), "{p}.new.dat.br", "{p}.patch.dat") ||\n  abort("E1001: Could not write {p}.");']
    s += ['ui_print("Writing recovery");', 'show_progress(0.05, 5);', 'package_extract_file("recovery.img", "/dev/block/by-name/recovery") ||\n  abort("E3002: Could not write recovery.");',
          'set_progress(1.0);', f'ui_print("BrambleOS {version} is installed.");']
    return '\n'.join(s) + '\n'

def sign(path, key):
    """Android's whole-file signature: it covers all of the zip and sits in the zip's comment."""
    with open(path, 'r+b') as f:
        f.seek(-22, 2); end = f.read(22); assert end[:4] == b'PK\5\6' and end[20:] == b'\0\0', 'not a plain zip'
        signed = f.tell() - 2; f.seek(0)
        p = subprocess.Popen(['openssl', 'cms', '-sign', '-binary', '-noattr', '-md', 'sha256', '-outform', 'DER', '-signer', f'{key}.x509.pem', '-inkey', f'{key}.pk8', '-keyform', 'DER'], stdin=subprocess.PIPE, stdout=subprocess.PIPE)
        # openssl reads it all before it answers, so there's nothing to collect until the end.
        left = signed
        while left: d = f.read(min(1 << 22, left)); p.stdin.write(d); left -= len(d)
        p.stdin.close(); sig = p.stdout.read(); assert p.wait() == 0 and sig, 'signing failed'
        text = b'signed by BrambleOS\0'; tail = len(sig) + 6; size = len(text) + tail
        comment = text + sig + struct.pack('<H2sH', tail, b'\xff\xff', size); assert b'PK\5\6' not in comment and size < 65536
        f.seek(signed); f.write(struct.pack('<H', size) + comment)

def main():
    a = argparse.ArgumentParser(); [a.add_argument('--' + x, required=True) for x in ('system', 'product', 'recovery', 'updater', 'key', 'version', 'date')]
    a.add_argument('--vendor-bytes', type=int, default=0); a.add_argument('--super-bytes', type=int, default=0); a.add_argument('--quality', default='6'); a.add_argument('--patch-level', default='')
    a.add_argument('--url', default=''); a.add_argument('out'); o = a.parse_args(); out = pathlib.Path(o.out); out.unlink(missing_ok=True)
    assert open(o.recovery, 'rb').read(8) == b'ANDROID!', 'recovery.img is not a boot image'; assert open(o.updater, 'rb').read(5) == b'\x7fELF\2', 'updater is not a 64-bit program'
    with tempfile.TemporaryDirectory(dir=out.parent) as t:
        w = pathlib.Path(t); sizes = [(p, partition(p, getattr(o, p), w, o.quality)) for p in ('system', 'product')]
        if o.super_bytes: assert sum(s for _, s in sizes) + o.vendor_bytes <= o.super_bytes, 'system and product no longer fit on the phone'
        (w / 'dynamic_partitions_op_list').write_text('# Vendor is not touched\n' + ''.join(f'resize {p} 0\n' for p, _ in sizes) + ''.join(f'resize {p} {s}\n' for p, s in sizes))
        (w / 'metadata').write_text(f'ota-type=BLOCK\npost-build-incremental={o.version}\npost-sdk-level=36\npost-timestamp={o.date}\npre-device={DEVICE}\n')
        (w / 'updater-script').write_text(script(o.version, sizes)); M = 'META-INF/com/google/android/'
        files = [('META-INF/com/android/metadata', w / 'metadata'), (M + 'update-binary', pathlib.Path(o.updater)), (M + 'updater-script', w / 'updater-script'), ('dynamic_partitions_op_list', w / 'dynamic_partitions_op_list')]
        for p, _ in sizes: files += [(f'{p}.{x}', w / f'{p}.{x}') for x in ('transfer.list', 'patch.dat', 'new.dat.br')]
        with zipfile.ZipFile(out, 'w', zipfile.ZIP_STORED) as z:
            for name, f in files + [('recovery.img', pathlib.Path(o.recovery))]:
                i = zipfile.ZipInfo(name, (2009, 1, 1, 0, 0, 0)); i.external_attr = (0o755 if name.endswith('binary') else 0o644) << 16; i.file_size = f.stat().st_size
                i.compress_type = zipfile.ZIP_DEFLATED if name in ('recovery.img', M + 'update-binary') else zipfile.ZIP_STORED
                with z.open(i, 'w') as d, open(f, 'rb') as s:
                    while b := s.read(1 << 22): d.write(b)
    sign(out, o.key); size = out.stat().st_size; h = hashlib.sha256()
    with open(out, 'rb') as f:
        while b := f.read(1 << 22): h.update(b)
    if size >= 2 ** 31: print('WARNING: over 2 GB, which is more than GitHub Releases takes', file=sys.stderr)
    entry = {'datetime': int(o.date), 'type': 'unofficial', 'version': o.version, 'files': [{'filename': out.name, 'os_patch_level': o.patch_level or None, 'os_sdk_level': 36, 'sha256': h.hexdigest(), 'size': size, 'url': o.url or f'https://github.com/Raidenplays/Bramble/releases/download/v{o.version}/{out.name}'}]}
    (out.parent / f'{DEVICE}.json').write_text(json.dumps([entry], indent=2) + '\n'); print(f'  {out.name}: {size >> 20} MB, signed')
if __name__ == '__main__': main()
