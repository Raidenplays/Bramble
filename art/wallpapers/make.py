"""Paints every wallpaper and puts them in the system: the picker's list, and Bramble as the one the phone starts with."""
import pathlib, sys, cv2
here = pathlib.Path(__file__).parent; sys.path.insert(0, str(here)); import paint
v = here.parents[1] / 'rom/source/vendor/bramble'; res = v / 'wallpapers/res'; [p.unlink() for p in (res / 'drawable-nodpi').glob('*')]; J = [cv2.IMWRITE_JPEG_QUALITY, 92]
for name, title, f in paint.ALL:
    a = paint.finish(f()); cv2.imwrite(str(res / f'drawable-nodpi/{name}.jpg'), a, J); cv2.imwrite(str(res / f'drawable-nodpi/{name}_small.jpg'), cv2.resize(a, (480, 480), interpolation=cv2.INTER_AREA), J)
    if name == 'bramble': cv2.imwrite(str(v / 'look/android/res/drawable-nodpi/default_wallpaper.jpg'), a, J)
    cv2.imwrite(str(here.parents[1] / f'app/src/test/resources/{name}.jpg'), cv2.resize(a, (720, 720), interpolation=cv2.INTER_AREA), J)
(res / 'values/strings.xml').write_text('<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <string name="app_name">BrambleOS wallpapers</string>\n    <string name="set">BrambleOS</string>\n    <!-- Spelt as the picker spells it. Bramble is in the list already. -->\n    <bool name="default_wallpapper_hidden">true</bool>\n' + ''.join(f'    <string name="{n}">{t}</string>\n' for n, t, _ in paint.ALL) + '</resources>\n')
(res / 'xml/wallpapers.xml').write_text('<?xml version="1.0" encoding="utf-8"?>\n<wallpapers>\n    <category id="bramble" title="@string/set" featured="bramble">\n' + ''.join(f'        <static-wallpaper id="{n}" src="@drawable/{n}" thumbnail="@drawable/{n}_small" title="@string/{n}" />\n' for n, _, _ in paint.ALL) + '    </category>\n</wallpapers>\n')
