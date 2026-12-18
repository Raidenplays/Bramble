# Bramble

An Android home screen, and later a ROM, built around a hub and live app frames. Inspired by BlackBerry 10. Not affiliated with BlackBerry.

## What's in the launcher

- **Hub**, left of home: every notification in one white list, with replies, snooze, mute, priority apps and an Ongoing section. Swipe right to dismiss, left to go home. The menu button slides the list aside to pick one app.
- **Active Frames**: your last eight apps as live tiles.
- **App pages**: 5 x 3 on square keyboard phones, 4 wide on tall ones. Long-press to pick an icon up. Drop it on another to make a folder, or let go without moving for its menu.
- **Quick settings**: pull down on the home screen. The icon switches a setting, its name opens the details. No notifications in there.
- **Search**: swipe up on an app page. On a phone with a keyboard, just start typing.
- **Its own status bar** while home is showing, with the clock in the middle.

## Build

    ./gradlew assembleRelease

Needs JDK 17 or newer and Android SDK 35. Without `keys/bramble.jks`, builds are signed with your own debug key.

## On the Titan Pocket

Over [roge-rm's LineageOS 23](https://github.com/roge-rm/titan-pocket-lineage) (Android 16), Bramble can be built into the system:

- **App switch key** opens Active Frames, with real pictures of your apps. The X really closes them. Press the key again for the last app.
- **One finger down from the top** of an app opens its menu: the app's own menu, its notifications, App info and Close. **Two fingers** open Bramble's quick settings, which replace Android's. On the home and lock screens one finger is enough.
- **Volume popup** after the Q10's, with album art and music controls. Music shortcuts (hold volume up for the next song) are in the Hub's menu, off to start with as on BlackBerry.
- **Type to act**: on the home screen type `call sam`, `text mom` or `email alex`, then Enter. It learns, so `ca` can become enough.
- **Hub keys**: C compose, S search, U next unread, T top, B bottom. In a message: R reply, N and P next and previous, W file.
- **Lock screen** with a big clock, new messages down the left, music and the camera. Swipe up to unlock. Android's own lock stays underneath and handles the PIN and fingerprint.
- **Peek:** in any app, swipe up from the bottom edge and across to the right for the Hub. Straight up goes to Active Frames.
- **The tour** at the end of setup has you try each swipe, like BB10 did. It's in the Hub's menu too.
- **Bedside clock:** red on black at the dimmest the screen goes, with your next alarm. It comes by itself on the lock screen from 8 at night if an alarm is set and the phone is charging, or pull down on the lock screen, or use the tile in quick settings. New messages stay quiet while it's up, and alarms still ring.
- **Wallpaper:** one page for the home and lock screens, with Bramble's pictures or your own, and a crop.
- **134 icons drawn by hand for popular downloaded apps** (`art/icons/apps`), from what each one does. None copy the app's logo. Hold the app to use its own symbol or icon instead.
- **Matching icons:** other apps' own one-colour symbols on a Bramble tile in the app's colour. Hold an app to give it back its own icon, or pick an icon pack.
- **Our own wallpapers:** twelve, painted for the square screen in `art/wallpapers`. Hold an app and choose Wallpaper to change it.
- **Our own sounds:** 10 ringtones, 12 notifications, 5 alarms, 6 timers and 24 system noises, written in `art/sounds`. They replace Android's.
- **The home button only reads your finger**, since a swipe leaves an app. Hold it to go home.
- **The Hub is the notification center.** It connects by itself, with no access setting to turn on.
- **Banners** for messages and calls, since Android stops showing its own once its shade is hidden.
- Wi-Fi, Bluetooth, mobile data, location and battery saving switch directly.
- **RCS without Google Messages** (experimental): a built-in client that authenticates with the SIM (GBA) to register for RCS, no Google app needed. Source and status in [open-rcs](https://github.com/Raidenplays/open-rcs).

It works because a small overlay names Bramble as Android's app switcher, and Android gives the switcher the access it needs. Nothing in LineageOS is replaced, so taking it out puts everything back.

Make the zips and the Windows installer:

    ./gradlew assembleRelease
    ANDROID_HOME=... rom/build.sh
    python3 installer/build.py

The message numbers in `SwitcherService` and the hidden calls in `Powers` were checked against LineageOS 23.2 for this phone. Check them again for any newer Android version.

Still to come: a BlackBerry look for Settings with music controls.

## Our own ROM

[`rom/source`](rom/source) builds the whole system from LineageOS source, with Bramble as part of it.

## Credits

Icons are from [Lucide](https://lucide.dev) (ISC). The font is [Open Sans](https://github.com/googlefonts/opensans) (SIL Open Font License 1.1). The app icons and emoji are drawn for Bramble. Small menu icons are from [Material Design Icons](https://pictogrammers.com) (Apache 2.0).

Email uses Eclipse's [Jakarta Mail](https://eclipse-ee4j.github.io/mail/) (EPL 2.0). BRM runs on Mozilla's [GeckoView](https://mozilla.github.io/geckoview/) (MPL 2.0). The ROM includes [microG](https://microg.org) (Apache 2.0) and a menu on top of LineageOS's recovery (Apache 2.0). Licences are in `licenses/`.
