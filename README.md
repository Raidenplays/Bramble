# Bramble

An Android home screen, and later a ROM, built around a hub and live app frames. Inspired by BlackBerry 10. Not affiliated with BlackBerry.

## What's in the launcher

- **Hub**, left of home: every notification in one list, with replies, snooze, mute, priority apps and an Ongoing section. Swipe right to dismiss, left to go home.
- **Active Frames**: your last eight apps as live tiles.
- **App pages**: long-press to pick an icon up. Drop it on another to make a folder, or let go without moving for its menu.
- **Quick settings**: pull down on the home screen. No notifications in there.
- **Search**: apps, Hub and web. On a phone with a keyboard, just start typing.

## Build

    ./gradlew assembleRelease

Needs JDK 17 or newer and Android SDK 35. Without `keys/bramble.jks`, builds are signed with your own debug key.

## ROM plan

The target is the Unihertz Titan Pocket, based on LineageOS 23 and [roge-rm's port](https://github.com/roge-rm/titan-pocket-lineage).

1. Ship Bramble as the only launcher and the recents provider, so Active Frames replaces the app switcher.
2. Remove the notification shade from SystemUI and put the quick settings panel in its place.
3. Add the peek gesture, so the Hub opens from inside any app.
4. Lock screen, banners and volume popup with music controls.

Icons are from Material Design Icons (Apache 2.0).
