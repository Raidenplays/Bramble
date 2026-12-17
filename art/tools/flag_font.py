#!/usr/bin/env python3
"""Bramble's country flags: the real flags, with our outline, gloss and shading, in Android's flag font.

usage: flag_font.py ANDROID_FLAG_FONT WAVED_SVG_FOLDER OUT_FONT     (needs: pip install fonttools cairosvg pillow numpy uharfbuzz opencv-python-headless)

WAVED_SVG_FOLDER is third_party/region-flags/waved-svg from github.com/googlefonts/noto-emoji. Those flags are public domain.
"""
import copy, io, pathlib, sys
import cairosvg, cv2, numpy as np, uharfbuzz as hb
from fontTools.ttLib import TTFont
from PIL import Image

UP, W, H, RIM = 4, 136, 128, (0x59, 0x62, 0x6C)

def finish(im):
    """im: RGBA at UP times the final size."""
    a = np.asarray(im).astype(np.float32); al = a[..., 3] / 255
    ys, xs = np.where(al > .5); x0, x1, y0, y1 = xs.min(), xs.max(), ys.min(), ys.max()
    k = min(1, (W * UP - 7 * UP) / (x1 - x0), (H * UP - 7 * UP) / (y1 - y0)); cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
    pm = np.dstack([a[..., :3] * al[..., None], al * 255])
    M = np.float32([[k, 0, W * UP / 2 - k * cx], [0, k, H * UP / 2 - k * cy]])
    pm = cv2.warpAffine(pm, M, (W * UP, H * UP), flags=cv2.INTER_AREA if k < 1 else cv2.INTER_LINEAR)
    al = np.clip(pm[..., 3] / 255, 0, 1); rgb = pm[..., :3] / np.maximum(al, 1e-4)[..., None]
    ys, xs = np.where(al > .5); x0, x1, y0, y1 = xs.min(), xs.max(), ys.min(), ys.max(); w, h = x1 - x0, y1 - y0
    Y, X = np.mgrid[0:H * UP, 0:W * UP].astype(np.float32)
    shine = np.clip(1 - (Y - y0) / (h * .5), 0, 1) * (((X - x0 - w * .42) / (w * .62)) ** 2 + ((Y - y0 - h * .14) / (h * .36)) ** 2 < 1)
    shine = cv2.GaussianBlur(shine.astype(np.float32), (0, 0), UP * .6) * .2
    shade = np.clip((Y - y0 - h * .55) / (h * .45), 0, 1) * .26
    rgb = rgb * (1 - shade[..., None]) + np.float32(RIM) * .4 * shade[..., None]; rgb = rgb * (1 - shine[..., None]) + 255 * shine[..., None]
    r = int(2.6 * UP); ring = cv2.dilate((al * 255).astype(np.uint8), cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * r + 1,) * 2)); ring = cv2.GaussianBlur(ring, (0, 0), UP * .35) / 255
    oa = al + ring * (1 - al); out = (rgb * al[..., None] + np.float32(RIM) * (ring * (1 - al))[..., None])
    pm = cv2.resize(np.dstack([out, oa * 255]).astype(np.float32), (W, H), interpolation=cv2.INTER_AREA)
    oa = np.clip(pm[..., 3:] / 255, 0, 1)
    return Image.fromarray(np.dstack([np.clip(pm[..., :3] / np.maximum(oa, 1e-3), 0, 255), oa * 255]).round().astype(np.uint8), 'RGBA')

def main(src, flags, out):
    t = TTFont(src); order = t.getGlyphOrder(); strike = t['CBDT'].strikeData[0]; f = hb.Font(hb.Face(hb.Blob.from_file_path(src))); done = {}
    def glyph(s):
        b = hb.Buffer(); b.add_str(s); b.guess_segment_properties(); hb.shape(f, b)
        return order[b.glyph_infos[0].codepoint] if len(b.glyph_infos) == 1 else None
    for p in sorted(pathlib.Path(flags).glob('*.svg')):
        cp = p.stem[len('emoji_u'):].split('_'); g = glyph(''.join(chr(int(c, 16)) for c in cp))
        if len(cp) != 2 or g not in strike: continue
        im = Image.open(io.BytesIO(cairosvg.svg2png(url=str(p), output_width=H * UP, output_height=H * UP))).convert('RGBA')
        big = Image.new('RGBA', (W * UP, H * UP)); big.paste(im, ((W - H) * UP // 2, 0)); done[g] = finish(big)
    for c in range(0x1F1E6, 0x1F200):  # the letters flags are spelled with, in Bramble's blue
        g = glyph(chr(c)); a = np.asarray(Image.open(io.BytesIO(strike[g].imageData)).convert('RGBA')).copy(); a[..., :3] = (0x1F, 0x9A, 0xDC)
        done[g] = finish(Image.fromarray(a, 'RGBA').resize((W * UP, H * UP), Image.LANCZOS))
    for g in [g for g in strike if g not in done and strike[g].imageData]:  # the one for a flag it doesn't know
        done[g] = finish(Image.open(io.BytesIO(strike[g].imageData)).convert('RGBA').resize((W * UP, H * UP), Image.LANCZOS))
    left = [g for g in strike if g not in done]
    for g, im in done.items():
        b = io.BytesIO(); im.save(b, 'PNG', optimize=True); m = strike[g]; assert (m.metrics.width, m.metrics.height) == (W, H)
        m.imageData = b.getvalue()
    t.save(out); print(f'{len(done)} done, left as they were: {left}')

if __name__ == '__main__': main(*sys.argv[1:])
