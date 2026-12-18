"""Turns Android's stock palette (an `aapt2 dump resources` of framework-res.apk) into BrambleOS's: BB10 blue, true greys.
Lightness is kept, so text stays as readable as Android's own.   make_colors.py dump.txt OUT.xml"""
import math, re, sys
def lin(c): c /= 255; return c / 12.92 if c <= .04045 else ((c + .055) / 1.055) ** 2.4
def lab(h):
    r, g, b = (lin(int(h[i:i + 2], 16)) for i in (0, 2, 4))
    x, y, z = (.4124 * r + .3576 * g + .1805 * b) / .95047, .2126 * r + .7152 * g + .0722 * b, (.0193 * r + .1192 * g + .9505 * b) / 1.08883
    f = lambda t: t ** (1 / 3) if t > .008856 else 7.787 * t + 16 / 116
    return 116 * f(y) - 16, 500 * (f(x) - f(y)), 200 * (f(y) - f(z))
def rgb(L, a, b):
    y = (L + 16) / 116; f = lambda t: t ** 3 if t ** 3 > .008856 else (t - 16 / 116) / 7.787
    x, z, y = f(y + a / 500) * .95047, f(y - b / 200) * 1.08883, f(y)
    o = (3.2406 * x - 1.5372 * y - .4986 * z, -.9689 * x + 1.8758 * y + .0415 * z, .0557 * x - .204 * y + 1.057 * z)
    ok = all(-.002 < v < 1.002 for v in o)
    return ok, '%02X%02X%02X' % tuple(round(255 * max(0, min(1, 12.92 * v if v <= .0031308 else 1.055 * v ** (1 / 2.4) - .055))) for v in o)
_, A, B = lab('0092CC'); H = math.atan2(B, A)
def blue(L, c):
    while c > 0:
        ok, s = rgb(L, c * math.cos(H), c * math.sin(H))
        if ok: return s
        c -= .5
    return rgb(L, 0, 0)[1]
FIX = {'system_primary_light': '0078AD', 'system_accent1_600_light': '0078AD', 'system_on_primary_light': 'FFFFFF',
       'system_primary_dark': '33ADE0', 'system_accent1_200_dark': '33ADE0', 'system_on_primary_dark': '000000',
       'system_surface_light': 'FCFCFC', 'system_background_light': 'FCFCFC', 'system_neutral1_50_light': 'FCFCFC',
       'system_surface_dark': '0A0A0A', 'system_background_dark': '0A0A0A',
       # Cards. In light they're all but the page's own colour, and so they are in dark.
       'system_surface_bright_dark': '121212'}
out = []
for n, h in sorted(set(re.findall(r'resource \S+ color/(system_\w+)[^\n]*\n\s+\(\) #ff([0-9a-f]{6})\n', open(sys.argv[1]).read()))):
    L, a, b = lab(h); c = math.hypot(a, b)
    if 'error' in n: continue
    if n in FIX: v = FIX[n]
    elif re.search(r'neutral|surface(?!_tint)|background|outline|text|white|black|shadow|scrim', n): v = rgb(L, 0, 0)[1]
    elif re.search(r'secondary|accent2', n): v = blue(L, c * .6)
    elif re.search(r'primary|accent|tertiary|tint|activated|highlight|control|brand|clock|theme|widget|shade|under|over|fixed|palette', n): v = blue(L, c * 1.7)
    else: print('left alone', n); continue
    out.append(f'    <color name="{n}">#{v}</color>')
open(sys.argv[2], 'w').write('<?xml version="1.0" encoding="utf-8"?>\n<!-- Made by make_colors.py -->\n<resources>\n' + '\n'.join(out) + '\n</resources>\n'); print(len(out), 'colours')
