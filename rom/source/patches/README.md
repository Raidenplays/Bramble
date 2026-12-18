Our own changes to Android go here as numbered .patch files, made from the top of the source tree (`a/frameworks/base/...`). They go on after the device ones.

- `0104` names the system: About phone shows `BrambleOS version 1.0`, its own line under the Android version. Change `BRAMBLE_OS_VERSION` there for each release; the ROM file takes its name from it.
- `0105` points Settings' Updater at `updates/titan_pocket.json` on this repo's `main`, instead of roge-rm's feed, whose builds are signed with his keys. An empty list means no updates.
- `0106` makes settings screens plain flat lists under one light title bar, with O and I on the switches. `0107` is the Settings main page: its title, short rows, a line under each, BB10's order. `0108` labels the version BrambleOS.
- `0109` makes that line read our number, and three quick taps on it open the Easter egg (`Egg.kt` in the app).
- `0110` is the Phone app after the Classic's: light tabs (Calls, Contacts, Dial Pad, Favorites), the number on a blue strip with whose it is above it, letters beside big numbers, a wide green Call bar, All and Missed over the calls, and a call screen that is the caller's picture over a white panel. `0111` is Contacts to match, with each letter on its own line.

- `0112` to `0126` give every other built-in app the same look, after BB10 10.3 (the Classic's): light title bars with a blue rule, light tabs, round main buttons, switches, menus and dialogs. The look itself isn't in them. They point each app at `vendor/bramble/kit`, so change it there (`make.py`) and every app follows.

- `0127` gives the phone's own keys a word bar: suggestions, autocorrect, an emoji button, and the keyboard's dark theme in BB10's colours. `PhysicalTyping.java` is the heart of it.
- `0128` makes the other keys do things. Fn opens the Hub (hold it for the flashlight), the side key opens the camera (hold it to search), Sym searches outside a text field, and Alt with a letter opens an app: A contacts, B browser, I pictures, K lock, L calendar, M messages, N music, O settings, P phone, T clock, U calculator. It also makes the fingerprint reader only that: a touch no longer goes home, holding it does, and neither happens while a finger is being read. And it presses the menu key when Bramble's app menu asks. Until the phone is set up, only the flashlight works.

- `0129` is the status bar, laid out like BB10's: battery on the left, the clock in the middle with a small AM or PM, Wi-Fi and signal on the right, all white. The strip is black over a light app and lets a dark one show through a little. The Wi-Fi and signal drawings are in `vendor/bramble/look/systemui`. It's as tall as a Classic's, 40 pixels on the same 720 pixel screen.
- `0130` teaches text layout, and the build's own font check, about Emoji 17 and 18. `0131` puts them in the keyboard's emoji picker. The emoji themselves are in `vendor/bramble/fonts/BrambleEmoji.ttf`, made from `art/emoji`.
- `0132` stops the keyboard's swipe guard from throwing away letters in the middle of typing.
- `0133` adds skin tones to the keyboard's emoji picker: hold an emoji to choose. `EmojiTones.java` is made from Unicode 18's list.
- `0134` switches the phone's recovery to Bramble's menu (`vendor/bramble/recovery`), stops it restarting by itself after 4 minutes, and lets the guard in `vendor/bramble/recovery/keep` put it back if something replaces it.
- `0135` is setup: BrambleOS's own welcome and finish pages, and the tour as the last step (`Tour.kt` in the launcher). The page asking to send usage numbers to LineageOS is gone, and they stay off. `0136` gives every setup page BB10's tall blue bar, the ones that belong to Settings too, and `0137` the two buttons along the bottom.
- `0140` (1.2) builds Bramble's Hub, banners, volume popup, quick settings and app menus into SystemUI. The code is in `vendor/bramble/system`, which the launcher is built from too.
- `0141` (1.2) is the root switch in Developer options. It's off until someone turns it on. `vendor/bramble/root` swaps the boot image, and `build.sh` makes the one with Magisk in it.
- `0142` (1.2) is how an app leaves when it isn't being swiped: it shrinks onto its Active Frame rather than dropping off the screen. The swipe itself is in `0140` (`BrambleSwipe.java`) and `Lift.kt`: it runs Android's own gesture transition, so it's the real app that moves, and the launcher tells SystemUI where the frame is.
- `0143` (1.2) makes the new message screen's text and icons dark, as its bar is light. `0144` draws the Clock app's face like the tour's, and opens on it. `0145` puts our icon in Files itself.
- `0146` (1.2) is Settings > System > Buttons: a press and a hold each for the Square button (Recent apps before), Fn, the side key and the fingerprint button, and Alt with a letter. Any of them can open any app. The two Pocket apps aren't on the home screen any more: they're "Keyboard and touchpad" under System and "App rotation" under Display.

`everywhere.py` runs after the patches and carries our wording into the languages and regions that have their own copy of it.

The colours, corners and font aren't patches: see `vendor/bramble/look` and `vendor/bramble/fonts`.

The app icons are overlays in `vendor/bramble/icons`, made from the drawings in `art/icons`. Edit a drawing there, then run `python3 art/icons/to_android.py rom/source/vendor/bramble/icons`.
- `0147` to `0155` (1.2) are from the second night with 1.1. `0147` takes Android 16's cards out from behind the rows in Settings, which had hidden in light mode and left a margin either side. `0148` gives the newer Settings pages, drawn by another library, the flat look, and `0149` does the Updates page. `0150` stops the keyboard going full screen, which turned any text box black. `0151` leaves out every setting that does nothing here or breaks something; the list is `BrambleFit.java`. `0152` makes Bramble the only app that can be the home screen. `0153` takes out Android's wallpaper app, and Bramble's own page opens instead. `0154` is the symbols in Settings. `0155` makes its switches square. What everything should look like is in `docs/UI.md`.
