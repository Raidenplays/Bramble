# Bramble's emoji

One file per emoji, named by its Unicode number, with the skin tone's number added for toned hands.

- Our own drawings: the faces, the people (their hands and props come from the set below), the cat faces, the hearts and symbols, the 16 new ones in Unicode 17 and 18 (but not the two thumbs), the keyboard phones, and the okay sign, posed from a photo.
- From Google's Noto Emoji (Apache License 2.0, `NOTO-EMOJI-LICENSE`), outlined, recoloured and shaded in our style: the other hands, the hands on faces, the animals, plants, food and drink, the monkeys and the masks, whole-body people and body parts, activities, travel and places, objects, and symbols (with the grey buttons in Bramble's blue). Each of those files says so at the top.

`art/tools/emoji_font.py ANDROID_FONT OUT_FONT` puts them into Android's emoji font.
The ROM uses the result, `rom/source/vendor/bramble/fonts/BrambleEmoji.ttf`. Run it again after drawing more. That takes about 40 minutes.
The 259 country flags are in a font of their own, made by `art/tools/flag_font.py`. They are the real flags, from the public
domain set in Google's Noto Emoji repository, with our outline, gloss and shading on top. Their colours and designs are not changed.

The font underneath is Google's Noto Color Emoji 2.057 (Unicode 18), `2D/fonts/Noto-COLRv1-noflags.ttf` from
github.com/googlefonts/noto-emoji at `v2026-09-24-unicode18_0`, under the SIL Open Font License (`NOTO-EMOJI-LICENSE` next to the font).
When moving to a newer one, its version goes in patch 0130.
