"""Turns the hand-drawn SVGs into Android's own icon format, and wraps each in an overlay for the app it belongs to.
Nothing is drawn here. to_android.py OUTPUT_FOLDER"""
import pathlib, re, shutil, sys
import xml.etree.ElementTree as E
here = pathlib.Path(__file__).parent; out = pathlib.Path(sys.argv[1]); S = '{http://www.w3.org/2000/svg}'
# overlay name: (drawing, app, the app's own name for its icon)
APPS = {'Phone': ('phone', 'com.android.dialer', 'mipmap/ic_launcher'), 'Messages': ('messages', 'com.android.messaging', 'mipmap/ic_launcher'),
  'Contacts': ('contacts', 'com.android.contacts', 'mipmap/ic_launcher'), 'Camera': ('camera', 'org.lineageos.aperture', 'mipmap/ic_launcher'),
  'Calendar': ('calendar', 'org.lineageos.etar', 'mipmap/ic_launcher'), 'Settings': ('settings', 'com.android.settings', 'drawable/ic_launcher_settings'),
  'Clock': ('clock', 'com.android.deskclock', 'mipmap/ic_launcher'), 'Browser': ('browser', 'org.lineageos.jelly', 'mipmap/ic_launcher'),
  'Pictures': ('pictures', 'org.lineageos.glimpse', 'mipmap/ic_launcher'), 'PicturesOld': ('pictures', 'com.android.gallery3d', 'mipmap/ic_launcher'),
  'Music': ('music', 'org.lineageos.twelve', 'mipmap/ic_launcher'), 'Files': ('files', 'com.android.documentsui', 'drawable/launcher_icon mipmap/ic_launcher'),
  'Calculator': ('calculator', 'com.android.calculator2', 'mipmap/ic_launcher'), 'VoiceNotes': ('voicenotes', 'org.lineageos.recorder', 'mipmap/ic_launcher'),
  'Radio': ('radio', 'com.android.fmradio', 'mipmap/ic_launcher'), 'Equalizer': ('equalizer', 'org.lineageos.audiofx', 'mipmap/ic_launcher'),
  'Sim': ('sim', 'com.android.stk', 'mipmap/ic_launcher'), 'Keyboard': ('keyboard', 'com.android.inputmethod.latin', 'mipmap/ic_launcher'),
  'Updates': ('updates', 'org.lineageos.updater', 'mipmap/ic_launcher'), 'Documents': ('documents', 'org.lineageos.camelot', 'mipmap/ic_launcher'),
  # seen in Settings, permission pop-ups and notifications
  'Downloads': ('downloads', 'com.android.providers.downloads.ui', 'mipmap/ic_launcher_download'),
  'DownloadManager': ('downloads', 'com.android.providers.downloads', 'mipmap/ic_launcher_download'),
  'Wallpaper': ('wallpaper', 'com.android.wallpaper', 'mipmap/ic_launcher'),
  'LiveWallpaper': ('wallpaper', 'com.android.wallpaper.livepicker', 'mipmap/ic_launcher'),
  'Backup': ('backup', 'com.stevesoltys.seedvault', 'mipmap/ic_launcher'),
  'CallBackup': ('backup', 'com.android.calllogbackup', 'mipmap/ic_launcher'),
  'Emergency': ('emergency', 'com.android.emergency', 'mipmap/ic_launcher'),
  'Printing': ('printing', 'com.android.printspooler', 'drawable/ic_app_icon'),
  'PrintService': ('printing', 'com.android.bips', 'drawable/ic_printservice'),
  'Installer': ('installer', 'com.android.packageinstaller', 'drawable/ic_app_icon'),
  'Passwords': ('passwords', 'com.android.credentialmanager', 'mipmap/ic_launcher'),
  'PrivateSpace': ('privatespace', 'com.android.privatespace', 'mipmap/ic_app_icon'),
  'Tags': ('tags', 'com.android.apps.tag', 'mipmap/ic_launcher'),
  'Storage': ('storage', 'com.android.storagemanager', 'mipmap/ic_storage_manager_48px'),
  'Setup': ('setup', 'org.lineageos.setupwizard', 'mipmap/ic_launcher'),
  'Home': ('home', 'com.android.launcher3', 'mipmap/ic_launcher'),
  'SystemUI': ('home', 'com.android.systemui', 'drawable/android16_patch_adaptive'),
  'PhoneServices': ('phone', 'com.android.phone', 'mipmap/ic_launcher'),
  'PhoneCalls': ('phone', 'com.android.server.telecom', 'mipmap/ic_launcher'),
  'BlockedNumbers': ('phone', 'com.android.providers.blockednumber', 'mipmap/ic_launcher'),
  'MessageService': ('messages', 'com.android.mms.service', 'mipmap/ic_launcher'),
  'MessageStorage': ('messages', 'com.android.providers.telephony', 'mipmap/ic_launcher'),
  'ContactStorage': ('contacts', 'com.android.providers.contacts', 'mipmap/ic_launcher'),
  'CalendarStorage': ('calendar', 'com.android.providers.calendar', 'mipmap/ic_launcher'),
  'Bookmarks': ('browser', 'com.android.bookmarkprovider', 'mipmap/ic_launcher'),
  'WifiSignIn': ('browser', 'com.android.captiveportallogin', 'drawable/app_icon'),
  'Carrier': ('sim', 'com.android.carrierdefaultapp', 'mipmap/ic_launcher_android'),
  'PocketKeyboard': ('keyboard', 'org.lineageos.pocketinput.settings', 'mipmap/ic_launcher'),
  'Screensaver': ('pictures', 'com.android.dreams.phototable', 'mipmap/ic_launcher'),
  'SettingsStorage': ('settings', 'com.android.providers.settings', 'mipmap/ic_launcher_settings'),
  'LineageSettings': ('settings', 'org.lineageos.lineagesettings', 'mipmap/ic_launcher'),
  'SettingsSearch': ('settings', 'com.android.settings.intelligence', 'mipmap/ic_launcher'),
  'LineageParts': ('settings', 'org.lineageos.lineageparts', 'mipmap/ic_launcher'),
  'MicroG': ('services', 'com.google.android.gms', 'mipmap/ic_app mipmap/ic_app_settings'),
  'MicroGCompanion': ('installer', 'com.android.vending', 'mipmap/ic_app'),
  'Diagnostics': ('settings', 'com.android.devicediagnostics', 'mipmap/ic_launcher')}
HEAD = '<?xml version="1.0" encoding="utf-8"?>\n'
NS = 'xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"'
def layers(name):
    root = E.parse(here / f'{name}.svg').getroot(); grads = {g.get('id'): g for g in root.iter(S + 'linearGradient')}
    def paint(kind, v):
        if not v or v == 'none': return '', ''
        m = re.match(r'url\(#(\w+)\)', v)
        if not m: return f' android:{kind}Color="{v}"', ''
        g = grads[m[1]]; stops = ''.join(f'<item android:offset="{s.get("offset")}" android:color="{s.get("stop-color")}" />' for s in g)
        return '', f'<aapt:attr name="android:{kind}Color"><gradient android:type="linear" android:startX="{g.get("x1")}" android:startY="{g.get("y1")}" android:endX="{g.get("x2")}" android:endY="{g.get("y2")}">{stops}</gradient></aapt:attr>'
    def path(p, d=None):
        fa, fb = paint('fill', p.get('fill')); sa, sb = paint('stroke', p.get('stroke'))
        for a, b in (('fill-opacity', 'fillAlpha'), ('stroke-opacity', 'strokeAlpha'), ('stroke-width', 'strokeWidth'), ('stroke-linecap', 'strokeLineCap'), ('stroke-linejoin', 'strokeLineJoin')):
            if p.get(a): fa += f' android:{b}="{p.get(a)}"'
        s = f'<path android:pathData="{d or " ".join(p.get("d").split())}"{fa}{sa}' + (f'>{fb}{sb}</path>' if fb or sb else ' />')
        m = re.match(r'translate\(([-\d.]+),([-\d.]+)\)', p.get('transform') or '')
        return f'<group android:translateX="{m[1]}" android:translateY="{m[2]}">{s}</group>' if m else s
    wrap = lambda x: f'{HEAD}<vector {NS} android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n    ' + '\n    '.join(x) + '\n</vector>\n'
    return wrap([path(root.find(S + 'rect'), 'M0,0H108V108H0Z')]), wrap([path(p) for p in root.findall(S + 'path')])
def downloaded(res):
    """Our drawings for popular downloaded apps (x_*.svg), which Bramble shows itself. None of them copy the app's logo."""
    for f in sorted(here.glob('x_*.svg')):
        for side, xml in zip(('back', 'front'), layers(f.stem)): (res / f'{f.stem}_{side}.xml').write_text(xml)
ICON = HEAD + f'<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n    <background android:drawable="@drawable/bramble_icon_back" />\n    <foreground android:drawable="@drawable/bramble_icon_front" />\n</adaptive-icon>\n'
def main():
    bp = ['// Made by art/icons/to_android.py. One overlay per app, so its icon is ours everywhere Android shows it.']
    for old in out.iterdir():
        if old.is_dir() and old.name in APPS: shutil.rmtree(old)
    for n, (art, app, names) in APPS.items():
        d = out / n; (d / 'res/drawable').mkdir(parents=True); back, front = layers(art)
        (d / 'res/drawable/bramble_icon_back.xml').write_text(back); (d / 'res/drawable/bramble_icon_front.xml').write_text(front)
        for x in names.split():
            t, f = x.split('/'); (d / f'res/{t}-anydpi').mkdir(exist_ok=True); (d / f'res/{t}-anydpi/{f}.xml').write_text(ICON)
        (d / 'AndroidManifest.xml').write_text(f'''{HEAD}<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="ca.itsraiden.bramble.icon.{n.lower()}" android:versionCode="1" android:versionName="1">
    <uses-sdk android:minSdkVersion="36" android:targetSdkVersion="36" />
    <application android:hasCode="false" />
    <overlay android:targetPackage="{app}" android:isStatic="true" android:priority="520" />
</manifest>
''')
        bp.append(f'''
runtime_resource_overlay {{
    name: "BrambleIcon{n}",
    resource_dirs: ["{n}/res"],
    manifest: "{n}/AndroidManifest.xml",
    product_specific: true,
}}''')
    (out / 'Android.bp').write_text('\n'.join(bp) + '\n')
    (out / 'icons.mk').write_text('PRODUCT_PACKAGES += \\\n' + ' \\\n'.join(f'    BrambleIcon{n}' for n in APPS) + '\n'); print(len(APPS), 'icons')
if __name__ == '__main__': main(); downloaded(here.parents[1] / 'app/src/main/res/drawable')
