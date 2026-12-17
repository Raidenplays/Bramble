# Bramble's emoji

Our own drawings, one file per emoji, named by its Unicode number. Each expression is drawn by hand.
Emoji we haven't drawn yet stay Android's.

`art/tools/emoji_font.py ANDROID_FONT OUT_FONT` puts them into Android's emoji font.
The ROM uses the result, `rom/source/vendor/bramble/fonts/BrambleEmoji.ttf`. Run it again after drawing more.

The font underneath is Google's Noto Color Emoji 2.057 (Unicode 18), `2D/fonts/Noto-COLRv1-noflags.ttf` from
github.com/googlefonts/noto-emoji at `v2026-09-24-unicode18_0`, under the SIL Open Font License (`NOTO-EMOJI-LICENSE` next to the font).
When moving to a newer one, its version goes in patch 0130.
