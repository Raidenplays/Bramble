"""BrambleOS's wallpapers, painted at twice the Titan Pocket's square screen. Run: python3 paint.py OUT_DIR [NAME...]
They stay dark and calm through the middle, because white labels sit on top of them."""
import cairocffi as C, cv2, math, numpy as np, pathlib, random, sys
S, N = 720, 1440; K = N / S
ALL = []
def paper(title):
    def w(f): ALL.append((f.__name__, title, f)); return f
    return w
def rgb(h): return tuple(int(h[i:i + 2], 16) / 255 for i in (1, 3, 5))
def mix(a, b, t): a, b = rgb(a), rgb(b); return '#' + ''.join('%02X' % round(255 * (x + (y - x) * t)) for x, y in zip(a, b))
class Layer:
    "A see-through sheet to draw on."
    def __init__(s): s.s = C.ImageSurface(C.FORMAT_ARGB32, N, N); s.c = C.Context(s.s); s.c.scale(K, K); s.c.set_line_cap(C.LINE_CAP_ROUND); s.c.set_line_join(C.LINE_JOIN_ROUND)
    def px(s, blur=0):
        s.s.flush(); a = np.frombuffer(s.s.get_data(), np.uint8).reshape(N, N, 4).copy()
        if blur:
            q = 4 if blur > 6 else 1; b = cv2.resize(a, (N // q, N // q), interpolation=cv2.INTER_AREA) if q > 1 else a; b = cv2.GaussianBlur(b, (0, 0), blur * K / q); a = cv2.resize(b, (N, N), interpolation=cv2.INTER_CUBIC) if q > 1 else b
        return a
def over(base, *layers):
    "Lays sheets on a picture, in order. Each is (layer, blur, strength) or (layer, blur, strength, 'glow')."
    out = base.astype(np.float32)
    for l in layers:
        a = l[0].px(l[1]).astype(np.float32) * l[2]
        out = 255 - (255 - out) * (255 - np.minimum(a[..., :3], 255)) / 255 if len(l) > 3 else out * (1 - a[..., 3:] / 255) + a[..., :3]
    return out
def lin(x0, y0, x1, y1, *stops):
    g = C.LinearGradient(x0, y0, x1, y1); [g.add_color_stop_rgba(p, *rgb(c), *(r or [1])) for p, c, *r in stops]; return g
def rad(x, y, r, *stops, fx=None, fy=None):
    g = C.RadialGradient(x if fx is None else fx, y if fy is None else fy, 0, x, y, r); [g.add_color_stop_rgba(p, *rgb(c), *(q or [1])) for p, c, *q in stops]; return g
def sky(*stops, at=(0, 0, 0, S)):
    l = Layer(); l.c.set_source(lin(*at, *stops)); l.c.paint(); return l.px()[..., :3].astype(np.float32)
def fill(c, src, a=1):
    if isinstance(src, str): c.set_source_rgba(*rgb(src), a)
    else: c.set_source(src)
    c.fill()
def disc(c, x, y, r, src, a=1): c.arc(x, y, r, 0, 7); fill(c, src, a)
def curve(c, pts):
    "A smooth line through the points."
    c.move_to(*pts[0])
    for i in range(len(pts) - 1):
        p0, p1, p2, p3 = pts[max(0, i - 1)], pts[i], pts[i + 1], pts[min(len(pts) - 1, i + 2)]
        c.curve_to(p1[0] + (p2[0] - p0[0]) / 6, p1[1] + (p2[1] - p0[1]) / 6, p2[0] - (p3[0] - p1[0]) / 6, p2[1] - (p3[1] - p1[1]) / 6, *p2)
def leaf(c, x, y, n, a, light='#6CC596', dark='#2F7A53', vein='#A5E0BE', va=.35, w=1.0, teeth=9):
    "A bramble leaf: pointed, toothed along the edge, creased down the middle. Grows from x, y; a is the way it points (90 is up)."
    c.save(); c.translate(x, y); c.rotate(math.radians(-a)); c.scale(n, n)
    edge = lambda t: w * .34 * math.sin(math.pi * t ** .78) * (1 - .12 * t)
    for side, col in ((-1, light), (1, dark)):
        c.move_to(0, 0)
        for i in range(teeth):
            t1 = (i + 1) / teeth; tm = (i + .72) / teeth; c.line_to(tm, side * edge(tm) * 1.0 + side * .012); c.line_to(min(1, t1 - .012), side * edge(t1) * .95) if i < teeth - 1 else c.line_to(1, 0)
        c.line_to(0, 0); g = C.LinearGradient(0, 0, 1, side * .2); r = rgb(col); g.add_color_stop_rgb(0, *[v * .72 for v in r]); g.add_color_stop_rgb(1, *[min(1, v * 1.12) for v in r]); c.set_source(g); c.fill()
    c.set_source_rgba(*rgb(vein), va); c.set_line_width(.014); c.move_to(0, 0); c.line_to(.95, 0); c.stroke(); c.set_line_width(.007)
    for i in range(1, 7):
        t = i / 7.6
        for side in (-1, 1): c.move_to(t, 0); c.curve_to(t + .06, side * edge(t) * .4, t + .10, side * edge(t) * .6, min(.97, t + .15), side * edge(min(.97, t + .15)) * .84); c.stroke()
    c.restore()
def fruit(c, x, y, r, tone=('#B79BFF', '#5B3FAE', '#1E1048'), a=0, cup=True, seed=1):
    "A blackberry: rows of little beads, lit from the top left, under a green cap."
    R = random.Random(seed); c.save(); c.translate(x, y); c.rotate(math.radians(a)); beads = []
    for row in range(-3, 4):
        v = row / 3.4; half = math.sqrt(max(0, 1 - abs(v) ** 2.3)) * (.92 if v < 0 else .86); k = max(1, round(half * 4.2))
        for i in range(k): u = ((i + .5) / k * 2 - 1) * half if k > 1 else 0; beads.append((u * .82 + R.uniform(-.02, .02), v * 1.08 + R.uniform(-.02, .02), .285 - .05 * abs(u)))
    beads.sort(key=lambda b: -(b[0] ** 2 + (b[1] * .9) ** 2)); c.scale(r, r); disc(c, 0, 0, .86, tone[2])
    for u, v, q in beads:
        lit = max(0, min(1, .62 - .42 * u - .42 * v)); mid = mix(tone[2], tone[1], .35 + .65 * lit); top = mix(tone[1], tone[0], lit)
        disc(c, u, v, q, rad(u, v, q, (0, top), (.55, mid), (1, mix(tone[2], '#000000', .25)), fx=u - q * .34, fy=v - q * .36)); disc(c, u - q * .34, v - q * .4, q * .2, '#FFFFFF', .2 + .6 * lit)
    if cup:
        for i in (-62, -30, 0, 30, 62): c.save(); c.translate(0, -1.02); c.rotate(math.radians(i)); c.move_to(0, -.04); c.curve_to(-.17, .1, -.13, .34, 0, .5 - abs(i) / 400); c.curve_to(.13, .34, .17, .1, 0, -.04); fill(c, lin(0, 0, 0, .5, (0, '#2F7A53'), (1, '#7FD3A3'))); c.restore()
    c.restore()
def stem(c, pts, w, col='#2A5F45', light='#5FA57F', thorns=0, seed=1):
    curve(c, pts); c.set_source_rgb(*rgb(col)); c.set_line_width(w); c.stroke(); c.save(); c.translate(-w * .16, -w * .2); curve(c, pts); c.set_source_rgba(*rgb(light), .55); c.set_line_width(w * .28); c.stroke(); c.restore(); R = random.Random(seed)
    for i in range(thorns):
        k = R.uniform(.05, .95) * (len(pts) - 1); j = min(int(k), len(pts) - 2); f = k - j; x, y = [pts[j][q] + (pts[j + 1][q] - pts[j][q]) * f for q in (0, 1)]; a = math.atan2(pts[j + 1][1] - pts[j][1], pts[j + 1][0] - pts[j][0]) + (1 if i % 2 else -1) * math.pi / 2; p = a + .5
        c.move_to(x + math.cos(a + 1.3) * w * .8, y + math.sin(a + 1.3) * w * .8); c.line_to(x + math.cos(p) * w * 1.9, y + math.sin(p) * w * 1.9); c.line_to(x + math.cos(a - 1.3) * w * .8, y + math.sin(a - 1.3) * w * .8); c.close_path(); fill(c, mix(col, '#B7467E', .35))
def ridge(c, y, amp, seed, src, rough=3, low=S + 10):
    R = random.Random(seed); ph = [(R.uniform(0, 6.3), R.uniform(.6, 1.4)) for _ in range(rough)]; c.move_to(-10, low)
    for i in range(-10, S + 12, 4): c.line_to(i, y - amp * sum(math.sin(i / S * 2 * math.pi * (k + 1) * .7 * q + p) / (k + 1) for k, (p, q) in enumerate(ph)))
    c.line_to(S + 10, low); c.close_path(); fill(c, src)
def ribbon(c, y0, y1, bend, thick, src, phase=0):
    n = 60; top = [(i / n * (S + 80) - 40, y0 + (y1 - y0) * i / n + bend * math.sin(i / n * math.pi * 1.6 + phase)) for i in range(n + 1)]; c.move_to(*top[0]); [c.line_to(*p) for p in top[1:]]
    for i in range(n, -1, -1): x, y = top[i]; c.line_to(x, y + thick * (.35 + .65 * math.sin(i / n * math.pi * .9 + .3 + phase * .4) ** 2))
    c.close_path(); fill(c, src)

@paper('Bramble')
def bramble():
    b = sky((0, '#1B1140'), (.5, '#2E1C66'), (1, '#143B4E'), at=(0, 0, S, S)); g = Layer(); disc(g.c, 470, 250, 330, rad(470, 250, 330, (0, '#7C5ED0', .55), (1, '#7C5ED0', 0))); disc(g.c, 120, 640, 300, rad(120, 640, 300, (0, '#2E9C8C', .5), (1, '#2E9C8C', 0)))
    far = Layer(); c = far.c; R = random.Random(5)
    for x, y, n, a in ((-20, 120, 190, 40), (90, -10, 170, -60), (640, -20, 200, 235), (740, 210, 190, 160), (730, 470, 200, 190), (-10, 440, 180, 15), (320, 760, 180, 70), (560, 740, 210, 110)): leaf(c, x, y, n, a, '#3F7F78', '#2A5570', va=.2)
    near = Layer(); c = near.c
    stem(c, [(-30, 600), (70, 628), (190, 690), (330, 742)], 11, thorns=5); stem(c, [(750, 40), (690, 110), (668, 220), (700, 330), (760, 400)], 11, thorns=6, seed=4); stem(c, [(668, 220), (620, 236), (590, 270)], 5); stem(c, [(70, 628), (84, 560), (70, 512)], 5); stem(c, [(690, 110), (610, 84), (560, 40), (540, -20)], 8, thorns=3, seed=8)
    for q in ((690, 112, 132, 215), (672, 236, 120, 120), (700, 330, 130, 200), (606, 82, 104, 250), (40, 620, 130, 110), (150, 668, 150, 60), (190, 690, 130, 12), (-8, 606, 90, 60), (70, 520, 88, 140), (700, 336, 110, 285)): leaf(c, *q, '#4C9E78', '#235A42', va=.28)
    fruit(c, 582, 312, 44, a=12); fruit(c, 92, 474, 33, ('#F59CC6', '#B7467E', '#4A1233'), a=-10, seed=3); fruit(c, 52, 688, 40, a=-18, seed=6); fruit(c, 648, 62, 27, ('#F59CC6', '#B7467E', '#4A1233'), a=30, seed=9)
    return over(b, (g, 40, 1), (far, 13, .75), (near, 0, 1))
@paper('Close Up')
def close_up():
    b = sky((0, '#2B1860'), (1, '#0C0620')); l = Layer(); c = l.c; R = random.Random(4); r = 108; pts = []
    for row in range(-1, 6):
        for col in range(-1, 6): pts.append((col * r * 1.5 + (row % 2) * r * .75 + R.uniform(-12, 12), row * r * 1.28 + R.uniform(-12, 12), r * R.uniform(.96, 1.08)))
    pts.sort(key=lambda p: -math.hypot(p[0] - 330, p[1] - 330))
    for x, y, q in pts:
        d = min(1, math.hypot(x - 200, y - 130) / 760); disc(c, x, y + 8, q * 1.04, '#05020F', .5); disc(c, x, y, q, rad(x, y, q, (0, mix('#8E6CE8', '#35206E', d)), (.5, mix('#5B3FAE', '#22124F', d)), (.88, mix('#2A1860', '#0F0728', d)), (1, mix('#4A2F90', '#1E1048', d)), fx=x - q * .3, fy=y - q * .34))
        c.save(); c.translate(x - q * .36, y - q * .44); c.rotate(-.65); c.scale(1, .55); disc(c, 0, 0, q * .24, rad(0, 0, q * .24, (0, '#FFFFFF', .62 * (1 - d * .75)), (1, '#FFFFFF', 0))); c.restore(); c.arc(x, y, q * .86, .5, 1.5); c.set_source_rgba(*rgb('#B7467E'), .28); c.set_line_width(7); c.stroke()
    return over(b, (l, 0, 1))
@paper('Under the Leaf')
def under_leaf():
    b = sky((0, '#2E8A5C'), (1, '#0A3527'), at=(0, 0, S, S)); g = Layer(); disc(g.c, 200, 170, 440, rad(200, 170, 440, (0, '#A6E08A', .6), (1, '#A6E08A', 0))); big, mid, small, shade = Layer(), Layer(), Layer(), Layer(); R = random.Random(2)
    rib = lambda t: (-70 + 860 * t, 760 - 760 * t - 70 * math.sin(math.pi * t)); n = 13
    def side(i, s, u):  # a side vein leaves the middle one and bends towards the tip
        x, y = rib(i / n); a = math.radians(38 + (66 if s > 0 else -50) * (1 - .34 * u)); return x + 640 * u * math.cos(a), y - 640 * u * math.sin(a)
    for l, w, col, a in ((big, 12, '#C8F2B4', .62), (shade, 34, '#062A1E', .42)): l.c.set_source_rgba(*rgb(col), a); l.c.set_line_width(w); curve(l.c, [rib(t / 12) for t in range(13)]); l.c.stroke()
    for s in (1, -1):
        for i in range(-5, n + 4):
            P = [side(i, s, u / 8) for u in range(9)]
            for l, w, col, a in ((mid, 4.6, '#C8F2B4', .55), (shade, 20, '#062A1E', .34)): l.c.set_source_rgba(*rgb(col), a); l.c.set_line_width(w); curve(l.c, P); l.c.stroke()
            small.c.set_source_rgba(*rgb('#C8F2B4'), .36)
            for k in range(15):  # small ones join it to the next, like rungs that aren't quite straight
                u = .05 + k * .065 + R.uniform(-.015, .015); (x0, y0), (x1, y1) = side(i, s, u), side(i + 1, s, u + R.uniform(-.05, .02)); mx, my = (x0 + x1) / 2 + R.uniform(-7, 7), (y0 + y1) / 2 + R.uniform(-7, 7); small.c.set_line_width(1.5); curve(small.c, [(x0, y0), (mx, my), (x1, y1)]); small.c.stroke()
                x2, y2 = side(i, s, u + .065); small.c.set_line_width(.9); curve(small.c, [(mx, my), ((mx + x2) / 2 + R.uniform(-4, 4), (my + y2) / 2 + R.uniform(-4, 4)), (x2, y2)]); small.c.stroke()
    return over(b, (g, 40, .7), (shade, 14, 1), (mid, 6, .3), (small, .5, .55), (mid, .5, .5), (big, .5, .62)) * .84
@paper('First Light')
def first_light():
    b = sky((0, '#26335F'), (.32, '#7A4F7C'), (.55, '#D9785F'), (.7, '#F2B067'), (1, '#F2B067')); g = Layer(); disc(g.c, 500, 420, 300, rad(500, 420, 300, (0, '#FFE6A6', .8), (.3, '#FFC777', .4), (1, '#FFC777', 0))); m = Layer(); c = m.c; disc(c, 500, 424, 44, '#FFF0C4')
    for y, a, s, t, u in ((452, 22, 3, '#B0607A', '#D98A72'), (498, 26, 8, '#7E4470', '#A85F72'), (548, 30, 12, '#4F2F62', '#7C4A70'), (604, 26, 21, '#2C2049', '#4A3160')): ridge(c, y, a, s, lin(0, y - a * 2, 0, y + 90, (0, t), (1, u)))
    n = Layer(); c = n.c; ridge(c, 672, 12, 5, '#150F2B'); R = random.Random(7)
    for x0, h in ((20, 150), (70, 96), (640, 170), (700, 120), (590, 84)):
        p = [(x0, 720), (x0 + h * .1, 690 - h * .5), (x0 + (h * .5 if x0 < 300 else -h * .5), 690 - h)]; curve(c, p); c.set_source_rgb(*rgb('#150F2B')); c.set_line_width(5); c.stroke()
        for j in range(5): u = .25 + j * .18; k = u * 2; i = min(1, int(k)); f = k - i; x, y = [p[i][q] + (p[i + 1][q] - p[i][q]) * f for q in (0, 1)]; leaf(c, x, y, h * .34, 150 if j % 2 else 30, '#1D1538', '#150F2B', va=0)
        disc(c, *p[2], 8, '#150F2B')
    return over(b, (g, 18, .8), (m, 0, 1), (n, 0, 1)) * .84
@paper('Night Hedge')
def night_hedge():
    b = sky((0, '#070C22'), (.6, '#14274F'), (1, '#27526F')); st = Layer(); R = random.Random(11)
    for _ in range(170): x, y = R.uniform(0, S), R.uniform(0, 480) ; disc(st.c, x, y, R.choice((.6, .8, 1, 1.5)), '#FFFFFF', R.uniform(.25, .9) * (1 - y / 640))
    g = Layer(); disc(g.c, 427, 116, 230, rad(427, 116, 230, (0, '#C9D8FF', .5), (.2, '#8FB0F0', .22), (1, '#8FB0F0', 0))); m = Layer(); disc(m.c, 427, 116, 36, rad(427, 116, 36, (0, '#FFFDF0'), (1, '#D9DDEB'), fx=415, fy=104)); [disc(m.c, x, y, r, '#B9C0D6', .45) for x, y, r in ((415, 110, 7), (439, 127, 9), (435, 101, 4), (420, 133, 4.5))]
    far = Layer(); ridge(far.c, 560, 22, 4, lin(0, 520, 0, 720, (0, '#1B3A5C'), (1, '#24506B'))); ridge(far.c, 606, 18, 9, '#12294A'); n = Layer(); c = n.c; ridge(c, 672, 14, 2, '#060B1C')
    for k in range(3):
        for i in range(44): x = i / 43 * 760 - 20 + R.uniform(-9, 9); edge = abs(x - 360) / 360; y = 706 + k * 16 - 84 * edge ** 1.6 - 14 * math.sin(x / 47) + R.uniform(-7, 7); leaf(c, x, y, R.uniform(48, 74) * (1.1 - k * .1), R.uniform(38, 142), ('#16284E', '#101D3C', '#0A132A')[k], ('#0D1936', '#0A122A', '#060B1C')[k], va=0)
    for x, y, r in ((64, 560, 13), (96, 590, 10), (668, 548, 14), (636, 584, 10), (694, 590, 11), (28, 600, 10)): fruit(c, x, y, r, ('#9FC0FF', '#37508F', '#0C1733'), cup=False, seed=int(x))
    return over(b, (st, 0, 1), (g, 10, 1), (m, 0, 1), (far, 0, 1), (n, 0, 1))
@paper('After Rain')
def after_rain():
    b = sky((0, '#0E5A63'), (.5, '#0A3B4C'), (1, '#0A1F33'), at=(S, 0, 0, S)); R = random.Random(21); f = Layer()
    for _ in range(26): x, y, r = R.uniform(-20, S + 20), R.uniform(-20, S + 20), R.uniform(26, 90); disc(f.c, x, y, r, R.choice(('#39B5A0', '#57B17E', '#2F7FBE', '#8ADBA9')), R.uniform(.08, .24))
    d = Layer(); c = d.c; put = []
    for _ in range(1500):
        r = R.choice((2.5, 4, 5, 7, 10, 15, 22, 30)) * R.uniform(.8, 1.15); x, y = R.uniform(0, S), R.uniform(0, S)
        if r > 12 and 120 < x < 600 and 140 < y < 580 and R.random() < .75: continue
        if len(put) < 190 and all(math.hypot(x - u, y - v) > (r + q) * 1.12 for u, v, q in put): put.append((x, y, r))
    for x, y, r in put: disc(c, x + r * .12, y + r * .22, r * 1.02, '#02121C', .38); disc(c, x, y, r, lin(0, y - r, 0, y + r, (0, '#0A3B4C', .9), (.55, '#2E9C94', .75), (1, '#B5F5DA', .95))); c.arc(x, y, r * .97, 0, 7); c.set_source_rgba(1, 1, 1, .16); c.set_line_width(max(.6, r * .05)); c.stroke(); c.save(); c.translate(x - r * .34, y - r * .42); c.rotate(-.6); c.scale(1, .6); disc(c, 0, 0, r * .24, '#FFFFFF', .9); c.restore()
    return over(b, (f, 16, 1), (d, 0, .95)) * .84
@paper('Lighthouse')
def lighthouse():
    b = sky((0, '#13233F'), (.45, '#3C5A7C'), (.66, '#C78F86'), (.72, '#E8B592'), (1, '#E8B592')); beam = Layer(); c = beam.c
    for x, y0, y1, a in ((-60, 130, 250, .42), (760, 268, 330, .32)): c.move_to(502, 262); c.line_to(x, y0); c.line_to(x, y1); c.close_path(); c.set_source(lin(502, 262, x, 190, (0, '#FFF1C4', a), (1, '#FFF1C4', 0))); c.fill()
    m = Layer(); c = m.c; c.rectangle(0, 496, S, 230); fill(c, lin(0, 496, 0, S, (0, '#B98784'), (.16, '#4C6C88'), (1, '#10253E'))); R = random.Random(3)
    for _ in range(80): y = 500 + 210 * R.random() ** 1.5; w = 14 + (y - 495) * .5; x = R.uniform(-20, S); c.move_to(x, y); c.curve_to(x + w * .3, y - 2, x + w * .7, y + 2, x + w, y); c.set_source_rgba(*rgb('#F4D3B0'), .28); c.set_line_width(1 + (y - 495) / 120); c.stroke()
    ridge(c, 486, 7, 14, '#5C6F8C', low=498); c.move_to(340, 560); c.curve_to(380, 520, 400, 470, 440, 446); c.curve_to(520, 424, 640, 438, 730, 410); c.line_to(730, 660); c.curve_to(640, 640, 560, 610, 500, 604); c.curve_to(430, 600, 380, 590, 340, 560); fill(c, lin(0, 420, 0, 640, (0, '#5E3B4A'), (.4, '#3A2740'), (1, '#171A30'))); c.move_to(424, 456); c.curve_to(520, 420, 640, 436, 730, 408); c.line_to(730, 430); c.curve_to(640, 452, 520, 440, 424, 462); c.close_path(); fill(c, '#3E7A5E')
    c.move_to(484, 440); c.line_to(490, 286); c.line_to(514, 286); c.line_to(520, 440); c.close_path(); fill(c, lin(484, 0, 520, 0, (0, '#FFF4E4'), (1, '#A99BA8'))); [(c.move_to(490.2 - (y - 286) * .039, y), c.line_to(513.8 + (y - 286) * .039, y), c.line_to(513.8 + (y - 258) * .039, y + 28), c.line_to(490.2 - (y - 258) * .039, y + 28), c.close_path(), fill(c, lin(484, 0, 520, 0, (0, '#E2695C'), (1, '#8A2B38')))) for y in (314, 370)]
    c.rectangle(484, 280, 36, 7); fill(c, '#22203A'); c.rectangle(493, 254, 18, 27); fill(c, '#FFF1C4'); c.move_to(488, 255); c.line_to(502, 238); c.line_to(516, 255); c.close_path(); fill(c, '#A52A2C'); c.rectangle(540, 412, 52, 28); fill(c, '#EDE2DA'); c.move_to(534, 414); c.line_to(566, 392); c.line_to(598, 414); c.close_path(); fill(c, '#7A2F3E'); c.rectangle(560, 420, 9, 10); fill(c, '#FFD57A')
    g = Layer(); disc(g.c, 502, 266, 90, rad(502, 266, 90, (0, '#FFF1C4', .9), (.25, '#FFE09A', .35), (1, '#FFE09A', 0))); return over(b, (m, 0, 1), (beam, 5, 1, 'glow'), (g, 3, 1, 'glow'))
@paper('Blue Ribbon')
def blue_ribbon():
    b = sky((0, '#03182B'), (.6, '#06395A'), (1, '#021220'), at=(0, 0, S, S)); l = Layer(); c = l.c
    for i, (y0, y1, bend, th, col, a, ph) in enumerate(((120, 520, 90, 250, '#087099', .55, .2), (260, 330, 130, 190, '#0092CC', .38, 1.1), (420, 250, -90, 170, '#1FB2E8', .26, .4), (560, 380, 70, 150, '#087099', .5, 1.9), (330, 600, 60, 90, '#7FDBFF', .16, 2.4))): ribbon(c, y0, y1, bend, th, lin(0, 0, S, 0, (0, col, a * .15), (.5, col, a), (1, col, a * .35)), ph)
    e = Layer(); d = e.c
    for y0, y1, bend, ph in ((120, 520, 90, .2), (260, 330, 130, 1.1), (420, 250, -90, .4), (560, 380, 70, 1.9)):
        curve(d, [(i / 20 * 800 - 40, y0 + (y1 - y0) * i / 20 + bend * math.sin(i / 20 * math.pi * 1.6 + ph)) for i in range(21)]); d.set_source(lin(0, 0, S, 0, (0, '#BFEFFF', 0), (.55, '#BFEFFF', .75), (1, '#BFEFFF', .05))); d.set_line_width(1.6); d.stroke()
    return over(b, (l, 1.2, 1), (e, 5, .8, 'glow'), (e, 0, .8))
@paper('Ember')
def ember():
    b = sky((0, '#2A0B18'), (.5, '#5E1A22'), (1, '#1C0A14'), at=(S, 0, 0, S)); l = Layer(); c = l.c
    for y0, y1, bend, th, col, a, ph in ((560, 150, 80, 230, '#A5302C', .6, .6), (420, 60, 110, 170, '#E0562A', .42, 1.4), (640, 330, -80, 190, '#F0A040', .26, .2), (700, 480, 60, 140, '#B7467E', .4, 2.1)): ribbon(c, y0, y1, bend, th, lin(0, 0, S, 0, (0, col, a * .2), (.55, col, a), (1, col, a * .3)), ph)
    s = Layer(); R = random.Random(17)
    for _ in range(90): x, y = R.uniform(0, S), R.uniform(0, S); disc(s.c, x, y, R.choice((.8, 1.2, 1.8, 2.8)), R.choice(('#FFD57A', '#FF9A57', '#FFE9BF')), R.uniform(.2, .8))
    return over(b, (l, 1.2, 1), (s, 5, .9, 'glow'), (s, 0, .7))
@paper('Facets')
def facets():
    b = sky((0, '#0C3B33'), (1, '#0A1C2A')); l = Layer(); c = l.c; R = random.Random(8); n = 7; q = S / n; P = {(i, j): (i * q + R.uniform(-.34, .34) * q * (0 < i < n), j * q + R.uniform(-.34, .34) * q * (0 < j < n)) for i in range(n + 1) for j in range(n + 1)}
    for i in range(n):
        for j in range(n):
            a, d, e, f = P[i, j], P[i + 1, j], P[i + 1, j + 1], P[i, j + 1]
            for t in (((a, d, e), (a, e, f)) if (i + j) % 2 else ((a, d, f), (d, e, f))):
                x, y = sum(p[0] for p in t) / 3, sum(p[1] for p in t) / 3; k = max(0, min(1, 1 - math.hypot(x - 560, y - 120) / 760)) ; col = mix(mix('#0B2236', '#2A7A63', k), '#7C5ED0' if R.random() < .14 else '#57B17E', R.uniform(0, .3) * (.3 + k)); c.move_to(*t[0]); c.line_to(*t[1]); c.line_to(*t[2]); c.close_path(); c.set_source_rgb(*rgb(col)); c.fill_preserve(); c.set_line_width(.6); c.stroke()
    return over(b, (l, 0, 1))
@paper('First Snow')
def first_snow():
    b = sky((0, '#24365E'), (.6, '#4F6C98'), (1, '#8FA6C4')); far = Layer(); ridge(far.c, 540, 24, 6, '#5F7CA5'); ridge(far.c, 596, 20, 10, '#7C96BA'); ridge(far.c, 660, 14, 3, lin(0, 640, 0, 720, (0, '#B4C6DC'), (1, '#93A9C6'))); n = Layer(); c = n.c
    for pts, w in (([(740, 620), (640, 500), (610, 360), (650, 210), (740, 120)], 10), ([(-30, 300), (60, 260), (120, 170), (110, 60), (60, -30)], 9), ([(640, 500), (560, 470), (500, 490)], 5), ([(120, 170), (190, 160), (232, 190)], 5), ([(612, 330), (560, 300), (540, 250)], 4)): stem(c, pts, w, '#4A2E3E', '#8A6275', thorns=5 if w > 8 else 0); c.save(); c.translate(0, -w * .5); curve(c, pts); c.set_source_rgba(1, 1, 1, .85); c.set_line_width(w * .42); c.stroke(); c.restore()
    for x, y, r, a in ((498, 520, 27, 0), (238, 222, 27, -8), (536, 228, 22, 10), (676, 566, 26, 12), (40, 296, 24, -10), (132, 88, 20, 6)): fruit(c, x, y, r, ('#FF9C93', '#C5303C', '#5A0F22'), a=a, seed=int(x)); c.save(); c.translate(x, y - r * .92); c.move_to(-r * .8, r * .12); c.curve_to(-r * .86, -r * .5, -r * .3, -r * .72, 0, -r * .66); c.curve_to(r * .36, -r * .72, r * .88, -r * .42, r * .8, r * .14); c.curve_to(r * .66, r * .42, r * .52, r * .08, r * .34, r * .16); c.curve_to(r * .16, r * .52, -r * .06, r * .12, -r * .24, r * .2); c.curve_to(-r * .46, r * .46, -r * .66, r * .34, -r * .8, r * .12); fill(c, lin(0, -r * .7, 0, r * .4, (0, '#FFFFFF'), (1, '#B9CBE4'))); c.restore()
    s1, s2 = Layer(), Layer(); R = random.Random(2)
    for _ in range(230): disc(s1.c, R.uniform(0, S), R.uniform(0, S), R.uniform(.8, 2.4), '#FFFFFF', R.uniform(.3, .85))
    for _ in range(16): disc(s2.c, R.uniform(0, S), R.uniform(0, S), R.uniform(7, 15), '#FFFFFF', .35)
    return over(b, (far, 0, 1), (s1, 0, .7), (n, 0, 1), (s2, 4, 1)) * .86
@paper('Slate')
def slate():
    b = sky((0, '#2B333B'), (1, '#12161A')); g = Layer(); disc(g.c, 540, 90, 520, rad(540, 90, 520, (0, '#6F7F8C', .5), (1, '#6F7F8C', 0))); l = Layer(); c = l.c
    for i in range(-18, 40):
        x = i * 40; c.move_to(x, -10); c.line_to(x - 420, S + 10); c.set_source_rgba(0, 0, 0, .22); c.set_line_width(14); c.stroke(); c.move_to(x + 8, -10); c.line_to(x - 412, S + 10); c.set_source_rgba(1, 1, 1, .045); c.set_line_width(1.4); c.stroke()
    v = Layer(); c = v.c; leaf(c, 450, 690, 330, 52, '#4A5762', '#343F49', vein='#8CCFA0', va=.5); fruit(c, 428, 655, 34, ('#B79BFF', '#5B3FAE', '#1E1048'), a=-20); return over(b, (g, 30, 1), (l, .4, 1), (v, 0, .95))

def finish(a):
    "A pinch of grain, so smooth skies don't show steps on the screen."
    r = np.random.default_rng(3); g = r.integers(-2, 3, (N, N, 1)) * .7; return np.clip(a + g, 0, 255).round().astype(np.uint8)
if __name__ == '__main__':
    out = pathlib.Path(sys.argv[1]); out.mkdir(parents=True, exist_ok=True)
    for name, title, f in ALL:
        if len(sys.argv) > 2 and name not in sys.argv[2:]: continue
        cv2.imwrite(str(out / f'{name}.png'), finish(f()), [cv2.IMWRITE_PNG_COMPRESSION, 3])
