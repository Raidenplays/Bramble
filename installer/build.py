#!/usr/bin/env python3
"""Packs the recovery zips into one Windows installer. Run after rom/build.sh."""
import base64, hashlib, pathlib, re, textwrap
root = pathlib.Path(__file__).resolve().parent.parent
v = re.search(r'versionName = "([^"]+)"', (root / 'app/build.gradle.kts').read_text())[1]
rom = root / 'build/rom'
s = (root / 'installer/installer.ps1').read_text().replace('@VERSION@', v).rstrip() + '\n\n<#FILES\n'
for name, f in (('install.zip', f'Bramble-{v}-titan_pocket.zip'), ('remove.zip', 'Bramble-remove-titan_pocket.zip')):
    b = (rom / f).read_bytes()
    s += f'\nFILE {name} {hashlib.sha256(b).hexdigest().upper()}\n' + '\n'.join(textwrap.wrap(base64.b64encode(b).decode(), 120)) + '\nEND\n'
assert s.isascii()
out = rom / f'Bramble-{v}-installer.bat'
out.write_bytes((s + '#>\n').replace('\n', '\r\n').encode())
print(out, out.stat().st_size)
