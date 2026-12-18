# BRM: Bramble RCS Messenger

RCS on the Titan, in the look of BlackBerry 10.3's messenger. It links to Google Messages on the phone that has your number.

Google blocks RCS on phones with an unlocked bootloader, so the Titan can't have it itself. BRM draws its own chat list,
conversations, pictures and new chats. Google's own [Messages for web](https://messages.google.com/web/) does the connecting,
out of sight in Firefox's engine (GeckoView), so Google does the sign-in and the linking and the app never sees your password.

- Chats come from the other phone's number. That phone has to stay on and online.
- `src/main/assets/look/look.js` is the bridge. It reads what the page shows, hands it to BRM on the same phone, and does in
  the page what you do in BRM. It has to read your messages for that. They go nowhere else. The names of your chats and the
  last line of each are kept in the app's private storage, so the list is there as soon as BRM opens.
- It leans on names in Google's page, so a change there can break parts of it. **Show Google's page** in the menu always works.
- Once a phone is linked, passing through Google's sign-in on the way in isn't taken for being signed out. BRM waits 15
  seconds first, and says yes to the page's "Remember this computer", which is what keeps the link.
- Links made by QR code don't last: Google's page throws them away each time it starts. BRM only offers the Google account way.
- The other way to do this, Beeper's, speaks Google's protocol without its page. That now needs a token that passes the app off
  as Google's page, and your Google login copied out of the browser, so BRM doesn't.
- To try it on a phone without the ROM: `gradle assembleRelease -Psmall` makes one half the size.
- With Gradle 9.6: `gradle testDebugUnitTest assembleRelease`, then `./slim.sh`, puts a new version in the ROM. The engine is too big for GitHub, so the ROM's build gets it from Mozilla (`rom/source/messenger.sh`).

Not made by or connected with Google or BlackBerry. GeckoView is Mozilla's, under the MPL 2.0.
