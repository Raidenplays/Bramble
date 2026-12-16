"""Makes BrambleOS's system font: Noto Sans (the same letter shapes as Open Sans, with far more languages), given the
line height Android's own layouts expect and a slant axis, because Android asks this one file for italics too.
make_font.py NotoSans.ttf Roboto-Regular.ttf(reference) OUT.ttf"""
import math, sys
from fontTools.ttLib import TTFont
from fontTools.ttLib.tables._f_v_a_r import Axis
from fontTools.ttLib.tables.TupleVariation import TupleVariation
src, ref, out = sys.argv[1:]
f, r = TTFont(src), TTFont(ref)
k = f['head'].unitsPerEm / r['head'].unitsPerEm
for t, names in (('hhea', ('ascent', 'descent', 'lineGap')), ('OS/2', ('sTypoAscender', 'sTypoDescender', 'sTypoLineGap', 'usWinAscent', 'usWinDescent'))):
    for n in names: setattr(f[t], n, round(getattr(r[t], n) * k))
f['head'].yMax, f['head'].yMin = round(r['head'].yMax * k), round(r['head'].yMin * k)
f['OS/2'].fsSelection = (f['OS/2'].fsSelection & ~128) | (r['OS/2'].fsSelection & 128)
if 'MVAR' in f: del f['MVAR']
f['gvar'].variations; f['HVAR'].table; [f['gvar'].variations.get(n) for n in f.getGlyphOrder()]; f['glyf'].glyphs
a = Axis(); a.axisTag, a.minValue, a.defaultValue, a.maxValue, a.flags = 'ital', 0, 0, 1, 0
a.axisNameID = f['name'].addName('Italic'); f['fvar'].axes.append(a)
for i in f['fvar'].instances: i.coordinates['ital'] = 0
if 'avar' in f: f['avar'].segments['ital'] = {-1.0: -1.0, 0.0: 0.0, 1.0: 1.0}
s = math.tan(math.radians(12)); glyf, gvar = f['glyf'], f['gvar']
for n in f.getGlyphOrder():
    g = glyf[n]
    if g.isComposite(): pts = [(c.x, c.y) if hasattr(c, 'x') else (0, 0) for c in g.components]
    elif g.numberOfContours > 0: pts = list(g.coordinates)
    else: continue
    d = [(round(y * s), 0) for x, y in pts] + [(0, 0)] * 4
    if any(x for x, _ in d): gvar.variations[n] = list(gvar.variations.get(n) or []) + [TupleVariation({'ital': (0.0, 1.0, 1.0)}, d)]
# HVAR describes widths per axis; a slant doesn't change them, but it must know how many axes there are.
store = f['HVAR'].table.VarStore.VarRegionList
from fontTools.ttLib.tables import otTables as ot
def widen(l):
    l.RegionAxisCount = 3
    for q in l.Region:
        x = ot.VarRegionAxis(); x.StartCoord = x.PeakCoord = x.EndCoord = 0; q.VarRegionAxis.append(x)
widen(store)
for t in ('GDEF',):
    if t in f and getattr(f[t].table, 'VarStore', None): widen(f[t].table.VarStore.VarRegionList)
if 'STAT' in f: del f['STAT']
f.save(out)
