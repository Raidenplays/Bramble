"""Makes the BrambleOS installer (.bat). Shares its phone helpers with installer.ps1.  build_rom.py VERSION OUT.bat"""
import pathlib, re, sys
here = pathlib.Path(__file__).parent
ver, out = sys.argv[1:]
app = (here / 'installer.ps1').read_text().replace('\r\n', '\n')
def fn(name):
    m = re.search(r'(?m)^function %s\b(?:[^\n]*\}$|(?s:.*?)^\}$)' % re.escape(name), app)
    if not m: raise SystemExit('No helper ' + name)
    return m.group(0)
helpers = [fn(n) for n in ('Log', 'Say', 'Head', 'Stop-Here', 'Find-Adb', 'State', 'Shell', 'Wait-State')]
helpers.append(re.search(r"(?m)^\$recoveryHash = .*$", app).group(0))
helpers += [fn(n) for n in ('Find-Recovery', 'Repair-Recovery', 'Get-Root', 'Wait-Boot')]
head = app[:app.index('#>') + 2].replace('Bramble for the Titan Pocket', 'BrambleOS for the Titan Pocket').replace('title Bramble installer', 'title BrambleOS installer')
body = (here / 'rom.ps1').read_text().replace('@VERSION@', ver).replace('#HELPERS', '\n'.join(helpers))
text = head + '\n\n' + body + '\n<' + '#FILES\n#>\n'
text.encode('ascii')
assert text.count('<' + '#FILES') == 1 and '@' + 'BACK' not in text
pathlib.Path(out).write_bytes(text.replace('\n', '\r\n').encode('ascii'))
