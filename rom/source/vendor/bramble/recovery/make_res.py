#!/usr/bin/env python3
"""Draws the recovery's pictures: its letters, the berry, the moving berry and the progress bar. make_res.py (needs Pillow and cairocffi)"""
import math, pathlib, cairocffi as C
from PIL import Image, ImageDraw, ImageFont
here = pathlib.Path(__file__).parent; out = here / 'res/images'; out.mkdir(parents=True, exist_ok=True); SANS = str(here.parent / 'fonts/BrambleSans.ttf')

def face(name, size, weight):
    f = ImageFont.truetype(SANS, size)
    try: f.set_variation_by_axes([{b'Weight': weight, b'Width': 100}.get(a['name'], a['default']) for a in f.get_variation_axes()])
    except OSError: pass
    up, down = f.getmetrics(); h = up + down; cs = [chr(i) for i in range(32, 127)] + [' ']; pad = 1
    cell = max(math.ceil(f.getlength(c)) for c in cs) + 2 * pad + 2
    im = Image.new('L', (cell * 96, h + 1), 0); d = ImageDraw.Draw(im)
    for i, c in enumerate(cs):
        one = Image.new('L', (cell, h), 0); ImageDraw.Draw(one).text((pad, 0), c, 255, font=f); im.paste(one, (i * cell, 0))
        d.line([(i * cell, h), (i * cell + cell - 1, h)], fill=round(f.getlength(c)))
    im.save(out / f'{name}.png'); print(name, im.size)

# The berry from Bramble World's icon: (across, down, size, colour), in a 72 wide square.
DROPS = [(48, 57.2, 5.2, '7C5ED0'), (60, 57.2, 5.2, '6A4BC0'), (43.4, 65, 5, '6A4BC0'), (64.6, 65, 5, '4C3296'), (54, 63, 5.6, '8F73DE'), (48.6, 70.4, 5, '5B3FAE'), (59.4, 70.4, 5, '4C3296'), (54, 73.8, 4.2, '6246B2')]
def rgb(h): return [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]
def berry(size, lit=lambda i: 0, grey=False, back=(0, 0, 0)):
    s = C.ImageSurface(C.FORMAT_ARGB32, size, size); c = C.Context(s); c.set_source_rgb(*back); c.paint()
    k = size / 40; c.scale(k, k); c.translate(-34, -41.5)
    def leaf(p, col):
        c.move_to(*p[0]); [c.curve_to(*q) for q in p[1:]]; c.close_path(); c.set_source_rgb(*rgb(col)); c.fill()
    leaf([(54, 53.4), (47.6, 53.8, 43.4, 51.4, 41.8, 46.6), (47.4, 45.6, 51.8, 47.6, 54, 53.4)], '8A8A8A' if grey else '57B17E')
    leaf([(54, 53.4), (60.4, 53.8, 64.6, 51.4, 66.2, 46.6), (60.6, 45.6, 56.2, 47.6, 54, 53.4)], '6E6E6E' if grey else '3F9467')
    c.move_to(54, 53.6); c.curve_to(52.8, 49.8, 53, 46.8, 54.8, 44.4); c.set_source_rgb(*rgb('5A5A5A' if grey else '2F7A53')); c.set_line_width(1.8); c.set_line_cap(C.LINE_CAP_ROUND); c.stroke()
    for i, (x, y, r, col) in enumerate(DROPS):
        a = rgb(col); t = lit(i); a = [sum(a) / 3 * .8] * 3 if grey else [v + (w - v) * t for v, w in zip(a, rgb('E4DCFF'))]
        c.arc(x, y, r, 0, 2 * math.pi); c.set_source_rgb(*a); c.fill()
    if not grey:
        c.set_source_rgba(*rgb('CFC2F5'), .9)
        for x, y, r in ((52.6, 61.2, 1.5), (46.8, 55.4, 1.2)): c.arc(x, y, r, 0, 2 * math.pi); c.fill()
    return s
def save(s, name):
    Image.frombuffer('RGBA', (s.get_width(), s.get_height()), bytes(s.get_data()), 'raw', 'BGRA', s.get_stride(), 1).convert('RGB').save(out / f'{name}.png')

face('bramble_title', 30, 500); face('bramble_item', 29, 400); face('bramble_small', 21, 400)
save(berry(50, back=rgb('262626')), 'logo_image'); save(berry(50, back=rgb('262626')), 'logo_image_switch'); save(berry(50, back=rgb('262626')), 'fastbootd')
# Light runs round the berry once a second and a half, 30 pictures at 20 a second.
ORDER = [0, 4, 7, 5, 2, 3, 6, 1]
for n in range(30):
    def lit(i, n=n):
        d = abs((n / 30 - ORDER.index(i) / 8 + .5) % 1 - .5); return max(0, 1 - d * 5) * .75
    save(berry(200, lit), f'loop{n:05d}')
s = berry(200, grey=True); c = C.Context(s); c.arc(160, 160, 34, 0, 2 * math.pi); c.set_source_rgb(0, 0, 0); c.fill(); c.arc(160, 160, 29, 0, 2 * math.pi); c.set_source_rgb(*rgb('E04A3F')); c.fill()
c.set_source_rgb(1, 1, 1); c.set_line_width(7); c.set_line_cap(C.LINE_CAP_ROUND); c.move_to(160, 145); c.line_to(160, 163); c.stroke(); c.arc(160, 175, 4, 0, 2 * math.pi); c.fill(); save(s, 'icon_error')
for n, col in (('progress_empty', '2E2E2E'), ('progress_fill', '0092CC')): Image.new('RGB', (480, 8), tuple(round(v * 255) for v in rgb(col))).save(out / f'{n}.png')
