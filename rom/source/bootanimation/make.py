#!/usr/bin/env python3
"""Draws BrambleOS's start-up animation: bootanimation.zip for the phone, and frames for a preview.
   make.py OUT_FOLDER"""
import math, os, random, sys, zipfile
import cairocffi as cairo
from PIL import Image, ImageDraw, ImageFont
W = H = 720; FPS = 30; INTRO = 84; LOOP = 75
HERE = os.path.dirname(os.path.abspath(__file__)); FONT = os.environ.get('FONT') or os.path.join(HERE, '../vendor/bramble/system/res/font')
OUT = sys.argv[1]
rnd = random.Random(7)
R = 31; CX = 360; TOP = 190
berry = []
for r, n in enumerate((3, 4, 5, 4, 3, 2)):
    for k in range(n):
        # Rounded off: rows curve with the berry, and the outer drupelets tuck in and shrink a little.
        u = (k - (n - 1) / 2) / 2; bend = (2.2 - r) * 5.5 * u * u
        berry.append((CX + u * 2 * R * 1.74 * (1 - .045 * abs(u) ** 1.5) * (.94 if n == 5 else 1) + rnd.uniform(-1.5, 1.5), TOP + r * R * 1.5 + bend + rnd.uniform(-1.5, 1.5), R * rnd.uniform(.98, 1.05) * (1 - .05 * abs(u))))
# It ripens from the tip up.
order = sorted(range(len(berry)), key=lambda i: -berry[i][1] + rnd.uniform(-16, 16)); when = {i: 6 + n * 2.1 for n, i in enumerate(order)}
clamp = lambda v: max(0., min(1., v)); ease = lambda t: 1 - (1 - clamp(t)) ** 3
def pop(t): t = clamp(t); return 1 + 2.2 * (t - 1) ** 3 + 1.2 * (t - 1) ** 2
mix = lambda a, b, t: tuple(x + (y - x) * t for x, y in zip(a, b))

def drupe(c, x, y, r, s, shine):
    c.set_source_rgba(0, 0, 0, .55); c.arc(x, y, r * s + 2.5, 0, 7); c.fill()
    g = cairo.RadialGradient(x - r * .35, y - r * .42, r * .08, x, y, r * 1.02 * max(s, .01))
    for p, a, b in ((0, (.46, .82, 1), (.88, .97, 1)), (.42, (.09, .56, .85), (.30, .74, .98)), (1, (.02, .20, .40), (.05, .32, .58))): g.add_color_stop_rgb(p, *mix(a, b, shine))
    c.set_source(g); c.arc(x, y, r * s, 0, 7); c.fill()
    c.set_source_rgba(1, 1, 1, (.5 + .4 * shine) * clamp(s)); c.save(); c.translate(x - r * .36 * s, y - r * .42 * s); c.rotate(-.7); c.scale(1, .6); c.arc(0, 0, r * .17 * s, 0, 7); c.restore(); c.fill()

def leaf(c, a, n, s):
    c.save(); c.translate(CX, TOP - R * .62); c.rotate(a); c.scale(s, s)
    c.move_to(0, 8); c.curve_to(-20, -n * .35, -9, -n * .8, 0, -n); c.curve_to(9, -n * .8, 20, -n * .35, 0, 8)
    g = cairo.LinearGradient(0, 8, 0, -n); g.add_color_stop_rgb(0, .20, .42, .22); g.add_color_stop_rgb(1, .46, .72, .36); c.set_source(g); c.fill_preserve()
    c.set_source_rgba(0, 0, 0, .45); c.set_line_width(2); c.stroke(); c.restore()

def word():
    im = Image.new('RGBA', (W, 120)); d = ImageDraw.Draw(im)
    f = [x for x in os.listdir(FONT) if 'light' in x.lower()][0]; f = ImageFont.truetype(os.path.join(FONT, f), 54)
    d.text((W / 2, 60), 'BrambleOS', font=f, fill=(255, 255, 255, 255), anchor='mm'); return im
WORD = word()

def frame(t, loop):
    """t counts frames. In the loop, light passes over the berry and is gone again by the end, so it repeats without a jump."""
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, W, H); c = cairo.Context(s)
    c.set_source_rgb(0, 0, 0); c.paint()
    on = 1 if loop else ease((t - 8) / 50); breath = .5 - .5 * math.cos(2 * math.pi * t / LOOP) if loop else 0
    g = cairo.RadialGradient(CX, 310, 20, CX, 310, 330); g.add_color_stop_rgba(0, .05, .34, .55, .42 * on + .10 * breath); g.add_color_stop_rgba(1, 0, .1, .2, 0); c.set_source(g); c.paint()
    for a, n, d in ((-1.25, 62, 0), (1.25, 62, 1), (-.66, 72, 2), (.66, 72, 3), (0, 66, 4)): leaf(c, a, n, 1 if loop else pop((t - 48 - d * 2) / 12) if t > 48 + d * 2 else 0.001)
    for i, (x, y, r) in enumerate(berry):
        c.set_source_rgba(.35, .55, .68, .20 * (1 if loop else clamp(t / 6))); c.set_line_width(1.6); c.arc(x, y, r - 1, 0, 7); c.stroke()
    for i, (x, y, r) in enumerate(berry):
        k = 1 if loop else (t - when[i]) / 10
        if k <= 0: continue
        if loop: p = (x + y * .8 - 420) / 420; shine = math.exp(-((t / LOOP * 2.3 - .65 - p) / .17) ** 2) * math.sin(math.pi * t / LOOP) ** .5 if 0 < t < LOOP else 0
        else: shine = clamp(1 - (t - when[i] - 3) / 14) * .85
        drupe(c, x, y, r, pop(k), shine)
    im = Image.frombuffer('RGBA', (W, H), bytes(s.get_data()), 'raw', 'BGRA', s.get_stride(), 1).convert('RGB')
    a = 1 if loop else ease((t - 60) / 20)
    if a > 0: im.paste((255, 255, 255), (0, int(492 + 10 * (1 - a))), WORD.getchannel('A').point(lambda v: int(v * a)))
    return im

os.makedirs(OUT, exist_ok=True)
with zipfile.ZipFile(os.path.join(OUT, 'bootanimation.zip'), 'w', zipfile.ZIP_STORED) as z:
    z.writestr('desc.txt', f'{W} {H} {FPS}\nc 1 0 part0\np 0 0 part1\n')
    n = 0
    for part, count in (('part0', INTRO), ('part1', LOOP)):
        for t in range(count):
            im = frame(t, part == 'part1'); p = os.path.join(OUT, f'f{n:04d}.png'); im.save(p); z.write(p, f'{part}/{t:04d}.png'); n += 1
