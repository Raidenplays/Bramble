# BRM: Bramble RCS Messenger

RCS on the Titan, in the look of BlackBerry 10.3's messenger. It links to Google Messages on the phone that has your number.

Google blocks RCS on phones with an unlocked bootloader, so the Titan can't have it itself. BRM runs Google's own
[Messages for web](https://messages.google.com/web/) in Firefox's engine (GeckoView) and changes only how it looks.
Google does the sign-in and the linking. The app never sees your password, and the script that applies the look never reads a message.

- Chats come from the other phone's number. That phone has to stay on and online.
- `src/main/assets/look` is the look. It leans on names in Google's page, so a change there can undo parts of it.
- To try it on a phone without the ROM: `gradle assembleRelease -Psmall` makes one half the size.
- With Gradle 9.6: `gradle testDebugUnitTest assembleRelease`, then `./slim.sh`, puts a new version in the ROM. The engine is too big for GitHub, so the ROM's build gets it from Mozilla (`rom/source/messenger.sh`).

Not made by or connected with Google or BlackBerry. GeckoView is Mozilla's, under the MPL 2.0.
