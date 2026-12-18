"""Draws docs/ui-sheet.png: every part of Bramble's look, light and dark, from the colours the apps really use.
Change something in make.py, run this again, and look at the picture before touching an app.   pip install cairosvg"""
import pathlib, re, html, cairosvg
HERE = pathlib.Path(__file__).parent; ROOT = HERE.parents[4]
def read(p): return dict(re.findall(r'<color name="bramble_(\w+)">(#\w+)<', (HERE / p).read_text()))
LIGHT = read('res/values/colors.xml'); DARK = {**LIGHT, **read('res/values-night/colors.xml')}
W, H = 420, 1146; out = []
def shape(p, c):
    at = dict(re.findall(r'android:(\w+)="([^"]*)"', p)); o = f'<path d="{at["pathData"]}" fill="{c if "fillColor" in at and not at["fillColor"].startswith("#00") else "none"}"'
    if 'strokeWidth' in at: o += f' stroke="{c}" stroke-width="{at["strokeWidth"]}" stroke-linecap="{at.get("strokeLineCap", "butt")}" stroke-linejoin="{at.get("strokeLineJoin", "miter")}"'
    return o + '/>'
def glyph(name, x, y, s, c):
    v = (HERE.parent / f'system/res/drawable/i_{name}.xml').read_text()
    return f'<g transform="translate({x},{y}) scale({s/24})">' + ''.join(shape(p, c) for p in re.findall(r'<path\b[^>]*>', v)) + '</g>'
def column(ox, c, name):
    o = []; y = 0
    def rect(x, y, w, h, f, r=0, extra=''): o.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{r}" fill="{f}" {extra}/>')
    def text(x, y, s, f, size=15.5, w=400, a='start'): o.append(f'<text x="{x}" y="{y}" font-size="{size}" font-weight="{w}" fill="{f}" text-anchor="{a}">{html.escape(s)}</text>')
    def head(s): nonlocal y; text(14, y + 15, s, c['text_dim'], 11, 600); y += 22
    def line(): rect(0, y, W, 1, c['line'])
    def switch(x, y, on, live=True): rect(x, y, 52, 28, c['blue'] if on else '#9A9A9A', 4, '' if live else 'opacity=".4"'); rect(x + (28 if on else 4), y + 4, 20, 20, '#FFF', 2)
    rect(0, 0, W, H, c['page'])
    rect(0, 0, W, 20, '#000'); text(W / 2, 15, '6:04 p.m.', '#FFF', 13, 600, 'middle'); rect(9, 6, 20, 9, 'none', 1.5, 'stroke="#FFF" stroke-width="1.3"'); rect(11.5, 8.5, 13, 4, '#FFF'); rect(30, 8.5, 1.8, 4, '#FFF'); o.append(glyph('wifi', W - 24, 3, 14, '#FFF'))
    rect(0, 20, W, 42, c['bar_top']); o.append(glyph('back', 10, 30, 22, c['bar_text'])); text(44, 47, f'Title bar, {name}', c['bar_text'], 17, 600); o.append(glyph('more', W - 34, 30, 22, c['bar_text'])); rect(0, 62, W, 2, 'url(#rule)')
    for i, t in enumerate(('Tabs', 'Chosen', 'Third')): text(W * (2 * i + 1) / 6, 88, t, c['blue'] if i == 1 else c['bar_dim'], 14, 600, 'middle')
    rect(W / 3, 99, W / 3, 3, c['blue']); y = 102; line(); y += 6
    head('ROWS: 54 tall, icon 12 in, lines edge to edge')
    for ic, a, b, s in (('settings', 'A row', 'What it says underneath', None), ('bell', 'On', '', (True, True)), ('lock', 'Off', '', (False, True)), ('alarm', 'On, but out of reach', '', (True, False))):
        line(); o.append(glyph(ic, 17, y + 15, 24, c['text_dim'])); text(60, y + (24 if b else 33), a, c['text'])
        if b: text(60, y + 42, b, c['text_dim'], 13)
        if s: switch(W - 66, y + 13, *s)
        y += 54
    line(); y += 10; head('BUTTONS: corners 4, no shadow')
    for i, (t, f, k) in enumerate((('Main', c['blue'], '#FFF'), ('Plain', c['panel_high'], c['text']), ('Held', c['deep'], '#FFF'), ('Text only', 'none', c['blue']))): rect(14 + i * 99, y, 92, 36, f, 4); text(60 + i * 99, y + 23, t, k, 14, 600, 'middle')
    y += 50; head('FIELD, TICK, CHOICE, SLIDER, PROGRESS')
    rect(14, y, 180, 34, c['page'], 2, f'stroke="{c["outline"]}"'); text(24, y + 22, 'Enter a message', c['text_dim'], 14); rect(212, y + 7, 20, 20, c['blue'], 2); o.append(glyph('check', 214, y + 9, 16, '#FFF')); rect(242, y + 7, 20, 20, 'none', 2, f'stroke="{c["outline"]}" stroke-width="1.6"')
    o.append(f'<circle cx="288" cy="{y+17}" r="9.2" fill="none" stroke="{c["blue"]}" stroke-width="1.6"/><circle cx="288" cy="{y+17}" r="4.6" fill="{c["blue"]}"/><circle cx="318" cy="{y+17}" r="9.2" fill="none" stroke="{c["outline"]}" stroke-width="1.6"/>')
    y += 48; rect(14, y + 9, 180, 4, c['panel_high']); rect(14, y + 9, 110, 4, c['blue']); rect(117, y, 14, 22, c['blue'], 2); rect(212, y + 9, 194, 4, c['panel_high']); rect(212, y + 9, 82, 4, c['blue'])
    y += 36; head('THE HUB: unread is bold, read is grey')
    for ic, k, a, b, w in (('text', '#F5B800', 'Alex', 'Nice, want to hop on the server after?', 600), ('phone', '#779933', 'Sam', 'Missed call', 600), ('mail', '#929292', 'GitHub', 'Your build finished', 400)):
        line(); o.append(glyph(ic, 13, y + 11, 22, k)); text(46, y + 19, a, c['text'], 15.5, w); text(46, y + 36, b, c['text_dim'], 12.8); text(W - 10, y + 18, '12:38 AM', c['text_dim'], 11, 400, 'end'); y += 44
    line(); rect(0, y + 1, W, 84, c['chat']); rect(14, y + 10, 150, 30, c['panel'] if name == 'dark' else '#FFF', 2); text(26, y + 30, 'Theirs', c['text'], 14.5); rect(W - 134, y + 46, 120, 30, '#0B3B52' if name == 'dark' else '#E3F3F9', 2); text(W - 120, y + 66, 'Yours', c['text'], 14.5)
    y += 94; head('DIALOG AND MENU: corners 4, one shadowless panel')
    rect(14, y, 222, 104, c['panel'], 4, f'stroke="{c["line"]}"'); text(28, y + 26, 'Delete this?', c['text'], 16, 600); text(28, y + 48, "It can't be brought back.", c['text_dim'], 13); text(138, y + 88, 'Cancel', c['blue'], 14, 600, 'end'); text(222, y + 88, 'Delete', c['error'], 14, 600, 'end')
    rect(252, y, 154, 104, '#1E1E1E'); [o.append(glyph(g, 262, y + 8 + i * 32, 20, '#FAFAFA')) or text(292, y + 23 + i * 32, t, '#FAFAFA', 14) for i, (g, t) in enumerate((('open', 'Open'), ('edit', 'Edit'), ('trash', 'Delete')))]; rect(252, y + 68, 154, 1, '#333')
    y += 116; head('ACTION BAR: 48 tall, the main thing in a circle 16 above it')
    y += 8; rect(0, y + 16, W, 48, c['bar_top']); o.append(f'<circle cx="{W/2}" cy="{y+24}" r="24" fill="{c["blue"]}"/>'); o.append(glyph('edit', W / 2 - 11, y + 13, 22, '#FFF')); text(W / 2, y + 60, 'Compose', c['bar_text'], 10.5, 400, 'middle')
    for x, g, t in ((W / 2 - 69, 'bell', 'Unread'), (W / 2 + 69, 'search', 'Search')): o.append(glyph(g, x - 12, y + 20, 24, c['bar_text'])); text(x, y + 60, t, c['bar_text'], 10.5, 400, 'middle')
    o.append(glyph('menu', 16, y + 29, 22, c['bar_text'])); o.append(glyph('more', W - 36, y + 29, 22, c['bar_text'])); y += 74
    head('COLOURS')
    for i, k in enumerate(('blue', 'deep', 'go', 'stop', 'bar_top', 'page', 'panel', 'panel_high', 'line', 'text', 'text_dim', 'outline')):
        x, q = 14 + i % 6 * 66, y + i // 6 * 50; rect(x, q, 60, 22, c[k], 0, f'stroke="{c["outline"]}" stroke-width=".6"'); text(x, q + 32, k, c['text_dim'], 9.5); text(x, q + 42, c[k], c['text_dim'], 8.5)
    y += 100; assert y <= H, y
    return f'<g transform="translate({ox},0)">' + '\n'.join(o) + '</g>'
svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {2*W+12} {H}" font-family="Open Sans, sans-serif"><defs><linearGradient id="rule"><stop offset="0" stop-color="#087099"/><stop offset="1" stop-color="#0092CC"/></linearGradient></defs><rect width="100%" height="100%" fill="#777"/>' + column(0, LIGHT, 'light') + column(W + 12, DARK, 'dark') + '</svg>'
cairosvg.svg2png(bytestring=svg.encode(), write_to=str(ROOT / 'docs/ui-sheet.png'), scale=2); print(ROOT / 'docs/ui-sheet.png')
