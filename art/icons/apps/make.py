"""Writes each drawing as ../x_NAME.svg, and the list Bramble uses to find them. Then run ../to_android.py."""
import importlib, pathlib, sys
here = pathlib.Path(__file__).parent; sys.path.insert(0, str(here)); import pen
for m in ('a_talk', 'b_play', 'c_life', 'd_work', 'e_shift'): importlib.import_module(m)
FIRST = {'discord': ['com.discord'], 'instagram': ['com.instagram.android', 'com.instagram.lite'], 'fdroid': ['org.fdroid.fdroid', 'org.fdroid.basic'], 'antennapod': ['de.danoeh.antennapod']}
every = dict(FIRST); every.update({n: list(p) for n, (_, _, p) in pen.ICONS.items()})
for n in pen.ICONS: assert n not in FIRST; (here.parent / f'x_{n}.svg').write_text(pen.draw(n))
seen = [p for l in every.values() for p in l]; assert len(seen) == len(set(seen)), [p for p in seen if seen.count(p) > 1]
(here.parents[2] / 'app/src/main/java/ca/itsraiden/bramble/DrawnList.kt').write_text('package ca.itsraiden.bramble\n\n/** Made by art/icons/apps/make.py: which app each drawing is for. */\ninternal val DRAWN: Map<String, Pair<Int, Int>> = listOf(\n' +
  ',\n'.join(f'    (R.drawable.x_{n}_back to R.drawable.x_{n}_front) to arrayOf({", ".join(chr(34) + q + chr(34) for q in p)})' for n, p in sorted(every.items())) + '\n).flatMap { (art, apps) -> apps.map { it to art } }.toMap()\n')
print(len(every), 'drawings for', len(seen), 'apps')
