"""Android keeps a copy of most labels for every language, Canadian and British English included, and a patch only changes the first.
This carries our few renamed ones to the rest.   everywhere.py SOURCE_FOLDER"""
import pathlib, re, sys
src = pathlib.Path(sys.argv[1])
# In every language: the name of the system. In the other kinds of English: whatever the first says.
NAME = {'lineage-sdk/lineage/res/res': ['lineage_version', 'lineage_updates'], 'packages/apps/SetupWizard/res': ['os_name', 'update_recovery_description']}
ENGLISH = {'packages/apps/Dialer/java/com/android/dialer/main/impl/bottomnav/res': ['tab_title_call_history'],
  'packages/apps/SetupWizard/res': ['update_recovery_title', 'update_recovery_setting', 'update_recovery_description']}
def change(res, names, only, f):
    n = 0
    for x in sorted((src / res).glob('values*/*.xml')):
        if x.parent.name == 'values' and only: continue
        if only and not x.parent.name.startswith(only): continue
        s = t = x.read_text(encoding='utf8')
        for k in names: t = re.sub(r'[ \t]*<string name="%s"[^>]*>.*?</string>\n?' % k, f, t, flags=re.S)
        if t != s: x.write_text(t, encoding='utf8'); n += 1
    return n
for r, names in ENGLISH.items(): print(f'  {r}: {change(r, names, "values-en", "")} other kinds of English')
for r, names in NAME.items(): print(f'  {r}: {change(r, names, None, lambda m: re.sub("Lineage ?OS", "BrambleOS", m[0]))} languages')
left = [str(x) for r, names in NAME.items() for x in (src / r).glob('values*/*.xml') for k in names if re.search(r'<string name="%s"[^>]*>[^<]*LineageOS' % k, x.read_text(encoding='utf8'))]
assert not left, left
