"""Every sound in BrambleOS, written out by hand. Run it to make them all."""
from instruments import *
RINGTONES, NOTIFICATIONS, ALARMS, TIMERS, UI = {}, {}, {}, {}, {}
def add(shelf, name):
    def w(f): shelf[name] = f; return f
    return w

# ---- Ringtones. They go round until somebody answers. ----
# BrambleOS's own five notes are D A F# E B: they open the main ringtone, and bits of them turn up all over the system.
@add(RINGTONES, 'Bramble')
def _():
    s = .16; T = Tune(64 * s)
    T.play(marimba, "D5' . A5 . F#5 . . E5 | B5' . . . . . A5, . | D5' . A5 . F#5 . . E5 | G5' . F#5 . E5 . . .", s, 0, .8, -.15)
    T.play(marimba, "D5' . A5 . F#5 . . E5 | B5' . . A5 . . F#5 . | G5' . B5 . A5 . . F#5 | E5' . . F#5 D5 . . .", s, 32 * s, .8, -.15)
    T.play(bell, ". . . . . . . . | B6, . . F#6, . . . . | . . . . . . . . | G6, . . D6, . . . .", s, 32 * s, .20, .4)
    T.play(soft, "D4+A4 . . . . . . . | G4+B4 . . . . . . . | D4+F#4 . . . . . . . | A3+E4 . . . . . . . | B3+F#4 . . . . . . . | G4+B4 . . . . . . . | E4+G4 . . . . . . . | A3+E4 . . . . . . .", s, 0, .22, 0, d=1.3)
    T.beat(wood(1250), '....x..x....x.x.' * 4, s, 0, .22, .35); T.beat(shake(), 'o.x.o.x.' * 8, s, 0, .10, -.4); return T.done(-13.5, loop=True)
@add(RINGTONES, 'Hedgerow')
def _():
    s = .175; T = Tune(48 * s, .2)
    T.play(pluck, "G4' D5 B4 G5 D5 B4 | E4' B4 G4 E5 B4 G4 | C4' G4 E4 C5 G4 E5 | D4' A4 F#4 D5 A4 F#5 | G4' D5 B4 G5 D5 B4 | B4' F#5 D5 B5 F#5 D5 | C5' G5 E5 C6 G5 E5 | D5' A5 F#5 A5 F#5 D5", s, 0, .55, -.2)
    T.play(kalimba, ". . . . . . | . . . . . . | . . . . . . | . . . . . . | B5' . . A5 . G5 | F#5' . . . . D5 | E5' . . G5 . E5 | D5' . . . . .", s, 0, .55, .3); return T.done(-14, loop=True)
@add(RINGTONES, 'Thicket')
def _():
    s = .135; T = Tune(64 * s, .12)
    T.play(marimba, "A4' . E5 A4 . E5 . G5 | A4' . E5 A4 . D5 . C5 " * 2, s, 0, .7, -.25); T.play(marimba, "F4' . C5 F4 . C5 . E5 | G4' . D5 G4 . B4 . D5 " * 2, s, 32 * s, .7, -.25)
    T.play(marimba, ". . . . . . . . | . . . . . . . . | A5' . . A5 . . G5 . | E5 . . . . . . . | C6' . . C6 . . A5 . | B5 . . . G5 . . . | C6' . . C6 . . A5 . | B5 . D6 . B5 . G5 .", s, 0, .6, .25)
    T.beat(wood(900), 'x..x..x.' * 8, s, 0, .34, .1); T.beat(wood(1400), '..x.....x.x.....' * 4, s, 0, .22, -.5); T.beat(shake(), 'oxox' * 16, s, 0, .09, .5); return T.done(-13.5, loop=True)
@add(RINGTONES, 'First Light')
def _():
    s = .25; T = Tune(32 * s, .34, 1.8)
    T.play(bell, "E5 . B5 . F#5 . . . | G#5 . . E6, . . . . | C#5 . A5 . E5 . . . | B4 . . F#5 . D#5 . .", s, 0, .5, -.15); T.play(vibes, "E4+G#4 . . . . . . . | C#4+G#4 . . . . . . . | A3+E4+C#5 . . . . . . . | B3+F#4 . . . . . . .", s, 0, .26, .2)
    T.play(glass, ". . . . . . B6, . | . . . . . . G#6, . | . . . . . . E6, . | . . . . . . . F#6,", s, 0, .22, .5); return T.done(-15, loop=True)
@add(RINGTONES, 'Old Exchange')
def _():  # the two gongs and hammer of a desk telephone
    T = Tune(6, .10, .6); r = 1 / 23
    for i in range(int(2 / r)): T.put(i * r, bell(1180 if i % 2 else 1395, d=1.3), .24 * (1 + .12 * rng.uniform(-1, 1)), -.25 if i % 2 else .25); T.put(i * r, wood(2600, .03), .1)
    return T.done(-13, loop=True)
@add(RINGTONES, 'Night Bus')
def _():
    s = .155; T = Tune(64 * s, .24, 1.3)
    T.play(soft, "C4' . . C4, . . Eb4 . | Bb3' . . Bb3, . . D4 . | Ab3' . . Ab3, . . C4 . | G3' . . G3, . B3 . D4 " * 2, s, 0, .5, 0, d=.6)
    T.play(vibes, "G5' . . Eb5 . . C5 . | D5' . . F5 . . . . | Eb5' . . C5 . . Ab4 . | B4' . . D5 . . . . | G5' . . Eb5 . . C6 . | Bb5' . . F5 . . D5 . | C5' . Eb5 . Ab5 . G5 . | F5' . . D5 . B4 . .", s, 0, .55, .15)
    T.beat(wood(1700, .05), '..x...x...x...xo' * 4, s, 0, .2, -.35); T.beat(shake(.05), '....X.......X...' * 4, s, 0, .22, .1); return T.done(-13.5, loop=True)
@add(RINGTONES, 'Jam Jar')
def _():
    s = .14; T = Tune(48 * s, .12)
    T.play(kalimba, "F5' . C5 A5 . F5 . . | Bb5' . A5 F5 . . C5 . | D5' . F5 A5 . C6 . . | Bb5' . G5 E5 . C5 . . | F5' . C5 A5 . F5 . . | D6' . C6 A5 F5 . . .", s, 0, .75, -.1, swing=.16)
    T.play(soft, "F4 . . A4 . . C4 . | Bb3 . . D4 . . F4 . | D4 . . F4 . . A3 . | C4 . . E4 . . G4 . | F4 . . A4 . . C4 . | Bb3 . C4 . F4 . . .", s, 0, .32, 0, swing=.16, d=.4); T.beat(wood(2000), 'x...x.o.' * 6, s, 0, .2, .4); return T.done(-13.5, loop=True)
@add(RINGTONES, 'Stem')
def _():
    T = Tune(4.2, .2, 1.1)
    for a in (0, .62): T.play(glass, "D5' A5 E6", .13, a, .7, -.1 + a / 3)
    T.play(soft, "D4+A4", .1, 0, .3, 0, d=1.4); T.play(glass, "F#6, . B6,", .13, 1.5, .3, .4); return T.done(-14, loop=True)
@add(RINGTONES, 'Switchboard')
def _():  # a desk phone from an office that still has a fax
    T = Tune(3.6, .06, .5)
    for a in (0, .5, 1.0):
        for i in range(9): T.put(a + i * .042, reed(hz('B5') if i % 2 else hz('E6'), .045), .5)
    return T.done(-14, loop=True)
@add(RINGTONES, 'Harvest')
def _():
    s = .15; T = Tune(64 * s, .18); up = lambda at, ns, v: [T.put(at + i * .016, pluck(hz(n), d=1.3, bright=.8), v, -.2 + i * .1) for i, n in enumerate(ns.split())]
    C, G, Am, F = 'C4 E4 G4 C5 E5', 'B3 D4 G4 B4 D5', 'A3 E4 A4 C5 E5', 'A3 C4 F4 A4 C5'
    for b, ch in enumerate((C, G, Am, F, C, G, F, G)):
        for i, v in ((0, .5), (3, .26), (4, .4), (6, .3)): up((b * 8 + i) * s, ch if i % 4 == 0 else ' '.join(reversed(ch.split()[1:])), v)
    T.play(kalimba, ". . . . . . . . | . . . . . . . . | . . . . . . . . | . . . . . . . . | G5' . E5 . G5 . C6 . | B5' . . G5 . . D5 . | A5' . . C6 . . A5 . | G5' . . . D5 . . .", s, 0, .6, .25); T.beat(wood(800), 'x...X...' * 8, s, 0, .22); return T.done(-13.5, loop=True)

# ---- Notifications. Short, and soft at the front. ----
def note(name, sec, loud=-16, **k):
    def w(f):
        def g(): T = Tune(sec, **k); f(T); return T.done(loud)
        NOTIFICATIONS[name] = g; return g
    return w
@note('Berry', 1.3)
def _(T): T.play(marimba, "D5 A5", .095, 0, .8, -.1); T.play(kalimba, "F#6", .1, .20, .55, .15)
@note('Leaf', 1.4)
def _(T): T.play(kalimba, "B5 . F#5", .085, 0, .8); T.play(glass, "E6,", .1, .17, .4, .2)
@note('Dew', 1.1)
def _(T): T.put(0, glide(620, 1500, .09, .05, .7), .8, -.1); T.put(.13, glide(820, 1980, .08, .05, .7), .55, .15)
@note('Twig', .6, -17, room=.08)
def _(T): T.put(0, wood(1150), .9, -.1); T.put(.085, wood(1540), .8, .1)
@note('Thorn', .9)
def _(T): T.play(pluck, "E6 B6", .07, 0, .8, bright=.9)
@note('Pip', .5, -17)
def _(T): T.play(glass, "A6", .1, 0, .8, d=.4)
@note('Acorn', 1.0)
def _(T): T.play(marimba, "A4 E5 A4,", .105, 0, .9)
@note('Ripple', 1.9, room=.3, size=1.5)
def _(T): T.play(vibes, "D5 F#5, A5, E6,", .07, 0, .7, 0)
@note('Robin', 1.1)
def _(T):
    for a, f, g, v in ((0, 2300, 3100, .6), (.09, 2900, 2350, .6), (.19, 2500, 3400, .5), (.27, 3300, 2700, .45)): T.put(a, glide(f, g, .07, .06), v)
@note('Lantern', 2.0, room=.3, size=1.6)
def _(T): T.play(bell, "F#5 . B5", .12, 0, .7)
@note('Pebble', .8)
def _(T): T.play(kalimba, "D5 D6,", .06, 0, .9)
@note('Sprout', 1.2)
def _(T): T.play(kalimba, "D5 E5 F#5 A5", .062, 0, .75, -.1)

# ---- Alarms. They start gently, and don't stay gentle. ----
@add(ALARMS, 'Sunrise')
def _():
    s = .24; T = Tune(64 * s, .28, 1.5); g = "D5 . A5 . F#5 . E5 . | B5 . . . A5 . . . | G5 . D5 . B4 . D5 . | E5 . . . A4 . . ."
    T.play(vibes, g, s, 0, .34, -.1); T.play(bell, g, s, 32 * s, .5, .1); T.play(soft, "D4+F#4 . . . . . . . | G4+B4 . . . . . . . | G4+D5 . . . . . . . | A3+E4 . . . . . . . " * 2, s, 0, .26, 0, d=1.8)
    T.play(marimba, "D6 . A5 . D6 . A5 . | D6 . B5 . D6 . B5 . | D6 . B5 . D6 . B5 . | C#6 . A5 . C#6 . E6 .", s, 32 * s, .34, .35); T.beat(wood(1500), 'x...x...' * 4, s, 32 * s, .2, -.3); return T.done(-14.5, loop=True)
@add(ALARMS, 'Up and At It')
def _():
    s = .125; T = Tune(64 * s, .1)
    T.play(marimba, "G5' . G5 D5 . G5 B5 . | A5' . A5 E5 . A5 C6 . | B5' . B5 G5 . B5 D6 . | C6' . B5 A5 . F#5 D5 . " * 2, s, 0, .8, -.1); T.play(soft, "G4 . D4 . G4 . D4 . | A4 . E4 . A4 . E4 . | G4 . D4 . B3 . D4 . | D4 . F#4 . A4 . D4 . " * 2, s, 0, .34, 0, d=.3); T.play(bell, "G6, . . . . . . . | . . . . . . . . | D6, . . . . . . . | . . . . . . . .", s, 32 * s, .3, .4)
    T.beat(wood(1000), 'X.x.X.xx' * 8, s, 0, .3, .2); T.beat(shake(), 'ox' * 32, s, 0, .12, -.4); return T.done(-12.5, loop=True)
@add(ALARMS, 'Bell Tower')
def _():
    s = .34; T = Tune(32 * s, .3, 2.0); T.play(bell, "F#5 D5 E5 A4 . . . . | A4 E5 F#5 D5 . . . . | B4 D5 A4 E5 . . . . | E5 F#5 D5 A4 . . . .", s, 0, .7, 0, d=2.9); T.play(bell, "D4 . . . . . . . " * 4, s, 0, .34, .1, d=2.9); return T.done(-13.5, loop=True)
@add(ALARMS, 'Kettle')
def _():
    T = Tune(6, .15, .9); x = t(4.6); f = 1250 + 1150 * np.clip(x / 2.6, 0, 1) ** 1.5 + 14 * np.sin(2 * np.pi * 6.5 * x); p = 2 * np.pi * np.cumsum(f) / SR; a = np.clip(x / 2.4, .05, 1) ** 1.6
    n = noise(4.6, 2500, 9000)[:len(x)]; T.put(0, fade((np.sin(p) + .4 * np.sin(1.26 * p) + .2 * np.sin(2 * p) + .35 * n) * a, .05, .5), .7)
    for i in range(34): T.put(rng.uniform(0, 4), wood(rng.uniform(350, 800), .06), .16 * rng.uniform(.4, 1), rng.uniform(-.5, .5))
    T.play(marimba, "D5 A5 F#5 . E5 B5", .09, 4.95, .7); return T.done(-13.5, loop=True)
@add(ALARMS, 'No Excuses')
def _():
    T = Tune(2.4, .03, .4)
    for a in (0, .3, .6, .9):
        for i, f in enumerate(('A5', 'E6')): T.put(a + i * .12, reed(hz(f), .11), .8)
    T.put(1.5, reed(hz('B5'), .5), .7); return T.done(-11.5, loop=True)

# ---- Timers. Short, and round again quickly: you're in the next room and something is boiling. ----
@add(TIMERS, 'Ready')
def _():  # the first three of Bramble's five notes, twice, then room to breathe
    T = Tune(2.4, .12, .8)
    for a in (0, .62): T.play(marimba, "D5' A5 F#6", .11, a, .85, -.1); T.play(kalimba, "D6 A6 F#6", .11, a, .34, .25)
    T.play(bell, "D6", .1, 1.24, .4, .1, d=1.0); return T.done(-13, loop=True)
@add(TIMERS, 'Egg Timer')
def _():  # clockwork: a few ticks, then the little hammer on the little bell
    T = Tune(3.0, .06, .4); r = 1 / 19
    for i in range(6): T.put(i * .125, wood(2100 if i % 2 else 1750, .04), .5, -.1)
    for i in range(int(1.7 / r)): T.put(.78 + i * r, bell(2210, d=.5), .34 * (1 + .12 * rng.uniform(-1, 1)), .1); T.put(.78 + i * r, wood(3100, .02), .12)
    return T.done(-13, loop=True)
@add(TIMERS, 'Oven')
def _():  # four beeps and a wait, like every cooker ever made
    T = Tune(1.9, .03, .3)
    for i in range(4): T.put(i * .24, reed(hz('B5'), .12), .8)
    return T.done(-13, loop=True)
@add(TIMERS, 'Counter Bell')
def _():  # somebody waiting at the pass
    T = Tune(2.6, .14, .9)
    for a, v in ((0, .9), (.34, .75)): T.put(a, bell(hz('E6'), d=1.7), v); T.put(a, wood(2800, .03), .25)
    return T.done(-14, loop=True)
@add(TIMERS, 'Teacup')
def _():  # the gentle one
    s = .15; T = Tune(24 * s, .24, 1.3); T.play(glass, "A5' . D6 . F#6 . E6 . | B5' . D6 . A5 . . . | . . . . . . . .", s, 0, .75, -.1); T.play(vibes, "D5 . . . . . . . | G4+B4 . . . . . . . | . . . . . . . .", s, 0, .3, .2); return T.done(-14.5, loop=True)
@add(TIMERS, 'Boiling Over')
def _():  # the one you can hear over a fan
    s = .1; T = Tune(16 * s, .05, .4); T.play(marimba, "B5' E6 B5' E6 B5' E6 B5' E6 | F#6' . F#6' . F#6' . . .", s, 0, .9, -.15); T.play(reed, "B5 . B5 . B5 . B5 . | F#6 . F#6 . F#6 . . .", s, 0, .34, .2, d=.07); T.beat(wood(1300), 'X.X.X.X.X.X.X...', s, 0, .3); return T.done(-12, loop=True)

# ---- The system's own little noises. Levels follow the ones they replace, so nothing jumps out. ----
def ui(name, sec, peak, **k):
    k.setdefault('room', .05); k.setdefault('size', .25)
    def w(f):
        def g(): T = Tune(sec, **k); f(T); return T.done(peak, kind='peak')
        UI[name] = g; return g
    return w
@ui('Lock', .24, -9.5)
def _(T): T.put(0, wood(1500, .06), .5); T.put(.055, wood(820, .12), 1); T.play(marimba, "D5", .1, .055, .35, d=.18)
@ui('Unlock', .24, -9.5)
def _(T): T.put(0, wood(900, .06), .6); T.put(.05, wood(1650, .12), .9); T.play(marimba, "A5", .1, .05, .4, d=.18)
@ui('Trusted', .1, -13)
def _(T): T.put(0, wood(1900, .08), 1)
@ui('Effect_Tick', .06, -15, room=0)
def _(T): T.put(0, wood(2300, .05), 1)
@ui('KeypressStandard', .07, -17, room=0)
def _(T): T.put(0, wood(1750, .05), 1); T.put(0, shake(.02, 2500, 7000), .25)
@ui('KeypressSpacebar', .09, -15, room=0)
def _(T): T.put(0, wood(1050, .07), 1); T.put(.004, wood(760, .07), .5)
@ui('KeypressDelete', .08, -15, room=0)
def _(T): T.put(0, wood(1400, .05), .9); T.put(.02, wood(1180, .05), .6)
@ui('KeypressReturn', .10, -13, room=0)
def _(T): T.put(0, wood(1250, .05), .8); T.put(.028, wood(1850, .06), .9)
@ui('KeypressInvalid', .18, -9)
def _(T): T.put(0, wood(520, .09), 1); T.put(.075, wood(480, .1), 1)
@ui('LowBattery', 1.2, -6, room=.12, size=.8)
def _(T): T.play(marimba, "F#5 . D5 . B4", .085, 0, .8)
@ui('ChargingStarted', 1.3, -11, room=.12, size=.8)
def _(T): T.play(kalimba, "D5 A5", .10, 0, .8)
@ui('WirelessChargingStarted', 1.3, -8, room=.12, size=.8)
def _(T): T.play(kalimba, "D5 A5", .10, 0, .8); T.play(glass, "D6,", .1, .2, .5)
@ui('Dock', .3, -6)
def _(T): T.play(marimba, "D5 A5", .06, 0, .9, d=.22)
@ui('Undock', .3, -6)
def _(T): T.play(marimba, "A5 D5", .06, 0, .9, d=.22)
@ui('InCallNotification', .3, -6)
def _(T): T.play(glass, "A5 E6", .07, 0, .8, d=.2)
@ui('NFCInitiated', .6, -7, room=.1)
def _(T): T.play(kalimba, "A5", .1, 0, .8, d=.5)
@ui('NFCSuccess', .9, -6, room=.1, size=.6)
def _(T): T.play(kalimba, "D5 F#5 A5", .07, 0, .8, d=.7)
@ui('NFCFailure', .7, -6, room=.1)
def _(T): T.play(marimba, "E5 . E5", .07, 0, .9, d=.4)
@ui('NFCTransferInitiated', .6, -7, room=.1)
def _(T): T.play(glass, "D5 A5", .06, 0, .8, d=.45)
@ui('NFCTransferComplete', .8, -7, room=.1)
def _(T): T.play(glass, "A5 D6", .07, 0, .8, d=.6)
def shut(T, at, v=1.0): T.put(at, wood(2700, .03), .5 * v); T.put(at, shake(.035, 1800, 7500), .9 * v); T.put(at + .004, wood(1300, .05), .5 * v)
@ui('camera_click', .24, -9, room=.04)
def _(T): shut(T, 0); shut(T, .085, .75)
@ui('camera_focus', .22, -8)
def _(T): T.play(glass, "E6 E6", .07, 0, .8, d=.1)
@ui('VideoRecord', .5, -10)
def _(T): T.play(glass, "A5", .1, 0, .9, d=.4)
@ui('VideoStop', .5, -10)
def _(T): T.play(glass, "A5 . E5", .075, 0, .9, d=.3)

if __name__ == '__main__':
    import pathlib, subprocess, sys
    out = pathlib.Path(sys.argv[1]); mk = []
    (out / 'timers/res/raw').mkdir(parents=True, exist_ok=True); (out / 'timers/res/values').mkdir(exist_ok=True); [p.unlink() for p in (out / 'timers/res/raw').glob('*.ogg')]
    for shelf, d in ((RINGTONES, 'ringtones'), (NOTIFICATIONS, 'notifications'), (ALARMS, 'alarms'), (UI, 'ui'), (TIMERS, 'timers/res/raw')):
        (out / d).mkdir(parents=True, exist_ok=True); [p.unlink() for p in (out / d).glob('*.ogg')]
        for name, f in shelf.items():
            y = f(); timer = shelf is TIMERS; file = ('timer_' + name.lower() if timer else name).replace(' ', '_') + '.ogg'; loop = ['-metadata', 'ANDROID_LOOP=true'] if timer or d in ('ringtones', 'alarms') else []
            subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 'f32le', '-ar', str(SR), '-ac', '2', '-i', '-', '-map_metadata', '-1', '-fflags', '+bitexact', '-c:a', 'libvorbis', '-q:a', '5', '-metadata', f'TITLE={name}', '-metadata', 'ARTIST=BrambleOS', *loop, str(out / d / file)], input=np.clip(y, -1, 1).astype('<f4').tobytes(), check=True)
            if not timer: mk.append(f'    vendor/bramble/sounds/{d}/{file}:$(TARGET_COPY_OUT_PRODUCT)/media/audio/{d}/{file}')
    # The timers go inside the Clock app, so they're in its list and not among the alarms everywhere else.
    (out / 'timers/res/values/names.xml').write_text('<?xml version="1.0" encoding="utf-8"?>\n<!-- Made by art/sounds/tunes.py. -->\n<resources>\n' + ''.join(f'    <string name="timer_{n.lower().replace(" ", "_")}" translatable="false">{n}</string>\n' for n in TIMERS) + '</resources>\n')
    (out / 'sounds.mk').write_text('# Made by art/sounds/tunes.py.\nPRODUCT_COPY_FILES += \\\n' + ' \\\n'.join(mk) + '\n'); print(len(mk), 'sounds')
