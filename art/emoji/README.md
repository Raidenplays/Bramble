# Bramble's emoji

One file per emoji, named by its Unicode number, with the skin tone's number added for toned hands.
The faces, hearts and objects are our own drawings. The okay sign is too, posed from a photo.
The other hands, and the hands on the hug, shush, oops, yawn, scream and thinking faces, start from the shapes in Google's Noto Emoji (Apache License 2.0, `NOTO-EMOJI-LICENSE`), recoloured,
outlined and shaded in our style. Each of those files says so at the top.
Emoji we haven't drawn yet stay Android's.

`art/tools/emoji_font.py ANDROID_FONT OUT_FONT` puts them into Android's emoji font.
The ROM uses the result, `rom/source/vendor/bramble/fonts/BrambleEmoji.ttf`. Run it again after drawing more.

The font underneath is Google's Noto Color Emoji 2.057 (Unicode 18), `2D/fonts/Noto-COLRv1-noflags.ttf` from
github.com/googlefonts/noto-emoji at `v2026-09-24-unicode18_0`, under the SIL Open Font License (`NOTO-EMOJI-LICENSE` next to the font).
When moving to a newer one, its version goes in patch 0130.
