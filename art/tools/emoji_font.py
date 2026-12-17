#!/usr/bin/env python3
"""Put Bramble's own emoji into Android's emoji font; everything not drawn yet stays Android's.

usage: emoji_font.py ANDROID_FONT OUT_FONT     (needs: pip install nanoemoji uharfbuzz)

A drawing is named by its Unicode number, or numbers joined by - for a skin tone: 1f44c.svg, 1f44c-1f3fd.svg.
"""
import copy, pathlib, shutil, subprocess, sys, tempfile
import uharfbuzz as hb
from fontTools.ttLib import TTFont
from fontTools.ttLib.tables import otTables as ot

ART = pathlib.Path(__file__).resolve().parent.parent / 'emoji'

def walk(p, fn):
    """Call fn on every paint under p."""
    fn(p)
    for a in ('Paint', 'SourcePaint', 'BackdropPaint'):
        q = getattr(p, a, None)
        if q is not None: walk(q, fn)

def glyphs(path, font):
    """Which glyph each of our drawings is in this font, found the way Android finds it."""
    f = hb.Font(hb.Face(hb.Blob.from_file_path(str(path)))); order = font.getGlyphOrder(); res = {}
    for s in ART.glob('*.svg'):
        b = hb.Buffer(); b.add_str(''.join(chr(int(c, 16)) for c in s.stem.split('-'))); b.guess_segment_properties(); hb.shape(f, b)
        if len(b.glyph_infos) != 1 or not b.glyph_infos[0].codepoint: sys.exit(f'{s.stem} is not one picture in {path}')
        res[s.stem] = order[b.glyph_infos[0].codepoint]
    if len(set(res.values())) != len(res): sys.exit(f'two drawings share a picture in {path}')
    return res

def ours(upem, width, asc, desc):
    d = pathlib.Path(tempfile.mkdtemp()); (d/'svg').mkdir()
    for f in ART.glob('*.svg'): shutil.copy(f, d/'svg'/f'emoji_u{f.name.replace("-", "_")}')
    subprocess.run(['nanoemoji', '--color_format=glyf_colr_1', f'--upem={upem}', f'--width={width}', f'--ascender={asc}',
                    f'--descender={desc}', '--output_file=b.ttf', *map(str, sorted((d/'svg').glob('*')))], cwd=d, check=True, capture_output=True)
    return d/'build'/'b.ttf'

def main(src, out):
    t = TTFont(src); cmap = t.getBestCmap()
    bpath = ours(t['head'].unitsPerEm, t['hmtx'][cmap[0x1f600]][0], t['hhea'].ascent, t['hhea'].descent)
    b = TTFont(bpath); theirs, mine = glyphs(src, t), glyphs(bpath, b)
    T, N = t['COLR'].table, b['COLR'].table
    # shapes
    new = {}
    for g in b.getGlyphOrder():
        if b['glyf'][g].isComposite(): sys.exit(f'composite glyph {g}')
        new[g] = 'bramble.' + g
    order = t.getGlyphOrder() + list(new.values())
    for g, n in new.items():
        t['glyf'].glyphs[n] = copy.deepcopy(b['glyf'][g]); t['hmtx'][n] = b['hmtx'][g]
        if 'vmtx' in t: t['vmtx'][n] = t['vmtx'][cmap[0x1f600]]
    t.setGlyphOrder(order); t['glyf'].glyphOrder = order
    # colours
    base = len(t['CPAL'].palettes[0])
    for p in t['CPAL'].palettes: p.extend(b['CPAL'].palettes[0])
    t['CPAL'].numPaletteEntries = len(t['CPAL'].palettes[0])
    # layers
    first = len(T.LayerList.Paint)
    def move(p):
        if p.Format == ot.PaintFormat.PaintColrLayers: p.FirstLayerIndex += first
        if getattr(p, 'PaletteIndex', 0xFFFF) not in (None, 0xFFFF): p.PaletteIndex += base
        if hasattr(p, 'Glyph'): p.Glyph = new[p.Glyph]
        for s in getattr(getattr(p, 'ColorLine', None), 'ColorStop', []):
            if s.PaletteIndex != 0xFFFF: s.PaletteIndex += base
    layers = list(N.LayerList.Paint) if N.LayerList else []
    for p in layers: walk(p, move)
    T.LayerList.Paint.extend(layers); T.LayerList.LayerCount = len(T.LayerList.Paint)
    recs = {r.BaseGlyph: r for r in T.BaseGlyphList.BaseGlyphPaintRecord}
    drawn = {r.BaseGlyph: r.Paint for r in N.BaseGlyphList.BaseGlyphPaintRecord}; done = 0
    for name, g in theirs.items():
        p = drawn[mine[name]]; walk(p, move); recs[g].Paint = p
        T.ClipList.clips[g] = N.ClipList.clips[mine[name]]; done += 1
    if done != len(list(ART.glob('*.svg'))): sys.exit(f'only {done} went in')
    t.save(out); print(f'{done} Bramble emoji in {out}')

main(*sys.argv[1:])
