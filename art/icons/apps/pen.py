"""A small pen for the icons of downloaded apps. Every drawing is laid out by hand in the files next to this one, on a 72 x 72 tile.
Curves are absolute M, L, C, Q and Z only. A fill is one colour, or two for top and bottom."""
import math, pathlib, re
BG = dict(red=('#DB5F52', '#6E1B1E'), orange=('#F0A346', '#A5520E'), yellow=('#F3CE5E', '#B27A12'), lime=('#B4CC58', '#50691A'), green=('#57A877', '#17492F'), teal=('#3BB0A2', '#0B4A46'),
  sky=('#74BBE8', '#24679E'), blue=('#3F86D8', '#123A78'), navy=('#4C6A9A', '#141F3E'), indigo=('#6C78D8', '#262B70'), purple=('#8A68CC', '#352068'), pink=('#DE6A9C', '#6B1C4C'),
  coral=('#EE8466', '#8A2452'), slate=('#5C7282', '#18242D'), brown=('#BC8D62', '#54331A'), black=('#4C5561', '#12151A'))
WHITE = ('#FFFFFF', '#D3DAE2'); CREAM = ('#FFF6DF', '#E6CF9F'); WOOD = ('#E0A869', '#A8692E'); GOLD = ('#FFDD7C', '#D9982B'); STEEL = ('#E4EAEF', '#97A5B1'); RED = ('#E2695C', '#A52A2C'); DARK = ('#4A5763', '#1C252D')
BERRY, ROSE, APPLE, LEAF, LIGHT, STEM, INK = '#6A4BC0', '#B7467E', '#D2473F', '#57B17E', '#8ADBA9', '#2F7A53', '#22303B'
ICONS = {}
out, defs, turn = [], [], None
def icon(bg, *packages):
    def wrap(f): ICONS[f.__name__] = (f, bg, packages); return f
    return wrap
def rot(a=None, x=36, y=36):
    global turn; turn = None if a is None else (math.radians(a), x, y)
def _pt(x, y):
    if turn: a, cx, cy = turn; x, y = cx + (x - cx) * math.cos(a) - (y - cy) * math.sin(a), cy + (x - cx) * math.sin(a) + (y - cy) * math.cos(a)
    return x + 18, y + 18
def _d(d):
    assert not re.search(r'[a-y]|[HVASTN]', d), d
    n = [float(v) for v in re.findall(r'-?\d*\.?\d+', d)]; assert len(n) % 2 == 0, d
    pts = [_pt(*n[i:i + 2]) for i in range(0, len(n), 2)]; it = iter(pts)
    s = re.sub(r'(-?\d*\.?\d+)[ ,]+(-?\d*\.?\d+)', lambda m: '%.5g,%.5g' % next(it), d); return s, pts
def _paint(f, pts):
    if isinstance(f, str): return f
    y = [p[1] for p in pts]; k = f'g{len(defs)}'
    defs.append(f'<linearGradient id="{k}" gradientUnits="userSpaceOnUse" x1="54" y1="{min(y):.5g}" x2="54" y2="{max(y):.5g}"><stop offset="0" stop-color="{f[0]}"/><stop offset="1" stop-color="{f[1]}"/></linearGradient>'); return f'url(#{k})'
def P(d, fill, o=1, s=0):
    "A filled shape. s drops a shadow under it."
    d, pts = _d(d)
    if s: out.append(f'<path d="{d}" fill="#000000" fill-opacity=".28" transform="translate(0,{s if s > 1 else 2})"/>')
    out.append(f'<path d="{d}" fill="{_paint(fill, pts)}"' + (f' fill-opacity="{o}"' if o != 1 else '') + '/>')
def L(d, c, w=2, o=1, s=0, cap='round'):
    "A line."
    d, pts = _d(d); t = f'fill="none" stroke-width="{w}" stroke-linecap="{cap}" stroke-linejoin="round"'
    if s: out.append(f'<path d="{d}" {t} stroke="#000000" stroke-opacity=".28" transform="translate(0,2)"/>')
    out.append(f'<path d="{d}" {t} stroke="{_paint(c, pts)}"' + (f' stroke-opacity="{o}"' if o != 1 else '') + '/>')
def ell(x, y, a, b):
    k = .5523; return f'M{x-a:.3f},{y:.3f} C{x-a:.3f},{y-b*k:.3f} {x-a*k:.3f},{y-b:.3f} {x:.3f},{y-b:.3f} C{x+a*k:.3f},{y-b:.3f} {x+a:.3f},{y-b*k:.3f} {x+a:.3f},{y:.3f} C{x+a:.3f},{y+b*k:.3f} {x+a*k:.3f},{y+b:.3f} {x:.3f},{y+b:.3f} C{x-a*k:.3f},{y+b:.3f} {x-a:.3f},{y+b*k:.3f} {x-a:.3f},{y:.3f}Z'
def box(x, y, w, h, r=0):
    if not r: return f'M{x},{y} L{x+w},{y} L{x+w},{y+h} L{x},{y+h}Z'
    k = r * .45; X, Y = x + w, y + h
    return f'M{x+r:.3f},{y:.3f} L{X-r:.3f},{y:.3f} C{X-k:.3f},{y:.3f} {X:.3f},{y+k:.3f} {X:.3f},{y+r:.3f} L{X:.3f},{Y-r:.3f} C{X:.3f},{Y-k:.3f} {X-k:.3f},{Y:.3f} {X-r:.3f},{Y:.3f} L{x+r:.3f},{Y:.3f} C{x+k:.3f},{Y:.3f} {x:.3f},{Y-k:.3f} {x:.3f},{Y-r:.3f} L{x:.3f},{y+r:.3f} C{x:.3f},{y+k:.3f} {x+k:.3f},{y:.3f} {x+r:.3f},{y:.3f}Z'
def O(x, y, r, fill, o=1, s=0): P(ell(x, y, r, r), fill, o, s)
def E(x, y, a, b, fill, o=1, s=0): P(ell(x, y, a, b), fill, o, s)
def R(x, y, w, h, r, fill, o=1, s=0): P(box(x, y, w, h, r), fill, o, s)
def ring(x, y, r, c, w, o=1, s=0): L(ell(x, y, r, r), c, w, o, s)
def leaf(x, y, n, a, light=LIGHT, dark=LEAF):
    "A two-tone leaf growing from x, y. a is the way it points: 0 right, 90 up."
    t = math.radians(-a); q = lambda u, v: f'{x+(u*math.cos(t)-v*math.sin(t))*n:.3f},{y+(u*math.sin(t)+v*math.cos(t))*n:.3f}'
    P(f'M{q(0,0)} C{q(.15,-.4)} {q(.6,-.48)} {q(1,0)} C{q(.6,.3)} {q(.2,.3)} {q(0,0)}Z', light); P(f'M{q(0,0)} C{q(.3,-.02)} {q(.7,-.04)} {q(1,0)} C{q(.6,.3)} {q(.2,.3)} {q(0,0)}Z', dark)
def berry(x, y, r, c=BERRY, s=0):
    O(x, y, r, c, 1, s); E(x - r * .34, y - r * .36, r * .27, r * .2, '#FFFFFF', .62)
def draw(name):
    f, bg, _ = ICONS[name]; out.clear(); defs.clear(); rot(); f(); rot(); a, b = BG[bg]
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72" width="720" height="720">\n<defs>\n' + f'<linearGradient id="bg" gradientUnits="userSpaceOnUse" x1="54" y1="18" x2="54" y2="90"><stop offset="0" stop-color="{a}"/><stop offset="1" stop-color="{b}"/></linearGradient>\n'
            + '\n'.join(defs) + '\n</defs>\n<rect x="18" y="18" width="72" height="72" fill="url(#bg)"/>\n' + '\n'.join(out) + '\n</svg>\n')
