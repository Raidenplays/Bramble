# Bramble

An Android home screen, and later a ROM, built around a hub and live app frames. Inspired by BlackBerry 10. Not affiliated with BlackBerry.

## What's in the launcher

- **Hub**, left of home: every notification in one white list, with replies, snooze, mute, priority apps and an Ongoing section. Swipe right to dismiss, left to go home. The menu button slides the list aside to pick one app.
- **Active Frames**: your last eight apps as live tiles.
- **App pages**: 5 x 3 on square keyboard phones, 4 wide on tall ones. Long-press to pick an icon up. Drop it on another to make a folder, or let go without moving for its menu.
- **Quick settings**: pull down on the home screen. No notifications in there.
- **Search**: swipe up on an app page. On a phone with a keyboard, just start typing.
- **Its own status bar** while home is showing, with the clock in the middle.

## Build

    ./gradlew assembleRelease

Needs JDK 17 or newer and Android SDK 35. Without `keys/bramble.jks`, builds are signed with your own debug key.

## ROM plan

The target is the Unihertz Titan Pocket on Android 16, over [roge-rm's LineageOS 23](https://github.com/roge-rm/titan-pocket-lineage). The first version is an add-on zip, flashed from recovery, rather than a full ROM build.

1. Bramble as the built-in launcher and the recents provider, so Active Frames replaces the app switcher.
2. The notification shade blocked, with the quick settings panel in its place.
3. The peek gesture, so the Hub opens from inside any app.
4. Lock screen, banners and volume popup with music controls. This part may need a full build.

## Credits

Icons are from [Lucide](https://lucide.dev) (ISC). The font is [Open Sans](https://github.com/googlefonts/opensans) (SIL Open Font License 1.1). Both licences are in `licenses/`.
