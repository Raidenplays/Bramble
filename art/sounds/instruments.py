"""The instruments BrambleOS's sounds are played on. Everything here is made from sine waves and noise; nothing is a recording."""
import numpy as np, re
SR = 44100
rng = np.random.default_rng(1014)
NOTE = {'C': 0, 'D': 2, 'E': 4, 'F': 5, 'G': 7, 'A': 9, 'B': 11}
def hz(n):
    m = re.fullmatch(r'([A-G])([#b]?)(\d)', n); k = NOTE[m[1]] + {'#': 1, 'b': -1, '': 0}[m[2]] + 12 * (int(m[3]) + 1); return 440 * 2 ** ((k - 69) / 12)
def t(sec): return np.arange(int(sec * SR)) / SR
def fade(x, a=.002, b=.01):
    n, m = int(a * SR), int(b * SR); x = x.copy(); x[:n] *= np.linspace(0, 1, n); x[-m:] *= np.linspace(1, 0, m); return x
def part(f, x, amp, decay, ph=0): return amp * np.sin(2 * np.pi * f * x + ph) * np.exp(-x / decay) if f < 17000 else 0 * x
def noise(sec, lo, hi):
    n = int(sec * SR); s = np.fft.rfft(rng.standard_normal(n)); f = np.fft.rfftfreq(n, 1 / SR); s *= np.exp(-((np.log2(np.maximum(f, 1) / np.sqrt(lo * hi))) / (np.log2(hi / lo) / 2)) ** 4); y = np.fft.irfft(s, n); return y / (np.abs(y).max() + 1e-9)
def marimba(f, d=.9):
    x = t(d); k = (440 / f) ** .5; y = part(f, x, 1, .26 * k) + part(3.93 * f, x, .30, .07 * k) + part(9.6 * f, x, .10, .025); m = int(.012 * SR); y[:m] += .22 * noise(.012, 900, 5000) * np.linspace(1, 0, m); return fade(y, .001, .05)
def kalimba(f, d=1.4):
    x = t(d); k = (440 / f) ** .4; y = part(f, x, 1, .42 * k) + part(2 * f, x, .16, .2 * k) + part(5.4 * f, x, .16, .06) + part(6.3 * f, x, .07, .04); m = int(.008 * SR); y[:m] += .3 * noise(.008, 1500, 7000) * np.linspace(1, 0, m); return fade(y, .001, .05)
def bell(f, d=2.4):
    x = t(d); return fade(part(f, x, 1, .8) + part(2.0 * f, x, .45, .5) + part(2.76 * f, x, .30, .35) + part(5.4 * f, x, .16, .16) + part(8.93 * f, x, .06, .07) + part(f * 1.003, x, .35, .7), .001, .1)
def vibes(f, d=2.2):
    x = t(d); return fade((part(f, x, 1, .75) + part(4 * f, x, .22, .25) + part(10 * f, x, .05, .04)) * (1 + .22 * np.sin(2 * np.pi * 5.2 * x)), .002, .1)
def glass(f, d=1.6):
    x = t(d); return fade(part(f, x, 1, .4) + part(2.32 * f, x, .3, .22) + part(4.25 * f, x, .18, .1) + part(6.63 * f, x, .08, .05), .0015, .1)
def pluck(f, d=1.8, bright=.5):
    "A plucked string: harmonics that die sooner the higher they are, plucked a fifth of the way along."
    x = t(d); y = 0 * x
    for k in range(1, 26):
        if k * f > 14000: break
        y += part(k * f * (1 + .00012 * k * k), x, np.sin(np.pi * k / 5) / k ** (1.45 - .5 * bright), (.75 * (330 / f) ** .5) / (1 + .42 * (k - 1)), k)
    return fade(y / np.abs(y).max(), .0012, .08)
def soft(f, d=1.0):
    "A round electric piano sort of note, for underneath."
    x = t(d); y = np.sin(2 * np.pi * f * x + 1.1 * np.exp(-x / .16) * np.sin(2 * np.pi * 2 * f * x)) * np.exp(-x / (.55 * d)); return fade(y, .006, min(.2, d / 3))
def reed(f, d=.3):
    x = t(d); y = sum(np.sin(2 * np.pi * k * f * x) / k for k in (1, 3, 5, 7) if k * f < 12000); return fade(y * .6, .004, .02)
def wood(f=1100, d=.16):
    x = t(d); y = part(f, x, 1, .022) + part(1.52 * f, x, .5, .014) + part(2.6 * f, x, .2, .008); return fade(y, .0006, .02)
def shake(d=.07, lo=4500, hi=11000):
    n = noise(d, lo, hi); x = t(d)[:len(n)]; return fade(n * np.exp(-x / (d / 3)), .006, .01)
def glide(f1, f2, d, decay=.1, shape=1.0):
    x = t(d); f = f1 + (f2 - f1) * (x / d) ** shape; return fade(np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-x / decay), .002, .012)

class Tune:
    "A stretch of stereo time to put notes in. loop: what rings past the end is folded back to the start, so it repeats without a gap."
    def __init__(s, sec, room=.16, size=.9): s.n = int(sec * SR); s.b = np.zeros((s.n + SR * 5, 2)); s.room, s.size = room, size
    def put(s, at, y, vel=1.0, pan=0.0):
        i = max(0, int(at * SR)); a = (pan + 1) * np.pi / 4; s.b[i:i + len(y), 0] += y * vel * np.cos(a) * 1.414; s.b[i:i + len(y), 1] += y * vel * np.sin(a) * 1.414
    def play(s, voice, grid, step, at=0.0, vel=1.0, pan=0.0, swing=0.0, human=.06, **kw):
        "grid: notes split by spaces, one a step. '.' rests, 'A4+C5' is a chord, a ' after a note is louder, a , softer."
        for i, w in enumerate(grid.replace('|', ' ').split()):
            if w == '.': continue
            v = vel * (1.3 if w.endswith("'") else .62 if w.endswith(',') else 1) * (1 + human * rng.uniform(-1, 1))
            for j, n in enumerate(w.rstrip("',").split('+')): s.put(at + (i + (swing if i % 2 else 0)) * step + j * .004, voice(hz(n), **kw), v, pan)
    def beat(s, y, grid, step, at=0.0, vel=1.0, pan=0.0):
        for i, w in enumerate(grid.replace('|', '').replace(' ', '')):
            if w != '.': s.put(at + i * step, y, vel * {'X': 1.25, 'x': .85, 'o': .5}[w], pan)
    def done(s, loud, peak=-1.0, loop=False, kind='loud'):
        y = s.b
        if s.room:
            m = int(s.size * SR); e = np.exp(-np.arange(m) / (m / 5.5)); k = min(m, int(.004 * SR)); N = 1 << (len(y) + m - 1).bit_length(); r = np.zeros_like(y)
            for c in (0, 1):
                h = rng.standard_normal(m) * e; h[:k] = 0; H = np.fft.rfft(h, N); f = np.fft.rfftfreq(N, 1 / SR); H *= 1 / (1 + (f / 4500) ** 2) * (f / (f + 260)); r[:, c] = np.fft.irfft(np.fft.rfft(y[:, c], N) * H, N)[:len(y)] / np.sqrt((e ** 2).sum())
            y = y + s.room * r
        if loop:
            z = y[:s.n].copy(); tail = y[s.n:]
            while len(tail): k = min(len(tail), s.n); z[:k] += tail[:k]; tail = tail[k:]
            y = z
        else:
            y = y[:s.n]; k = min(int(.06 * SR), s.n // 4); y[-k:] *= np.linspace(1, 0, k)[:, None]
        N = len(y); f = np.fft.rfftfreq(N, 1 / SR)                               # nothing under 140 Hz: a phone speaker only rattles at it
        y = np.stack([np.fft.irfft(np.fft.rfft(y[:, c]) * (f ** 4 / (f ** 4 + 140 ** 4)), N) for c in (0, 1)], 1)
        top = 10 ** (peak / 20)
        if kind == 'peak': return y / np.abs(y).max() * 10 ** (loud / 20)
        for _ in range(4): y = y * 10 ** ((loud - lufs(y)) / 20); y = top * np.tanh(y / top * 1.0) if np.abs(y).max() > top else y
        return y
def lufs(y):
    "How loud it sounds, the broadcast way (BS.1770), near enough: weighted, and quiet gaps left out."
    f = np.fft.rfftfreq(len(y), 1 / SR); w = (f ** 2 / (f ** 2 + 38 ** 2)) * np.sqrt((1 + (10 ** (4 / 20) * f / 1650) ** 2) / (1 + (f / 1650) ** 2)); p = sum(np.fft.irfft(np.fft.rfft(y[:, c]) * w, len(y)) ** 2 for c in (0, 1))
    n, h = int(.4 * SR), int(.1 * SR); c = np.concatenate([[0], np.cumsum(p)]); b = np.array([(c[min(i + n, len(p))] - c[i]) / n for i in range(0, max(1, len(p) - n + 1), h)]); L = -.691 + 10 * np.log10(b + 1e-12); b = b[L > -70]
    if not len(b): return -70.
    g = -.691 + 10 * np.log10(b.mean()) - 10; return -.691 + 10 * np.log10(b[-.691 + 10 * np.log10(b + 1e-12) > g].mean())
