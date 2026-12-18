# Email and Bluesky

On BlackBerry 10 email had no app to open. It was in the Hub with everything else, and accounts were added in Settings. This works the same way: there's no icon on the home screen.

- **In the Hub:** every recent message, read or not. Each account is in the Hub's side list, and Compose has "Email" and "Bluesky post".
- **Signing in:** Settings > Accounts > Add account, or "Add email or Bluesky" at the bottom of the Hub's side list.

## Email

AOL, Gmail, Yahoo, iCloud, Outlook, and anything else that speaks IMAP. All but Outlook sign in with an *app password*, which the service makes for one app and can take back at any time. New mail arrives straight away, over a connection that's kept open.

- Passwords are locked with a key in the phone's secure hardware. Nothing goes anywhere but your own mail server.
- A message can't run scripts. Its pictures aren't fetched until you tap "Show pictures", as that tells the sender you looked.
- Reading, deleting and writing all work without a connection, and catch up later.
- Keys, as on a BlackBerry: C compose, S search, R reply, L reply all, F forward, D delete, U unread, N and P next and previous, T and B top and bottom, Space to scroll.

### Outlook

Microsoft takes no passwords from mail apps, only its own sign-in page, and it has to know the app first. Register one at [entra.microsoft.com](https://entra.microsoft.com) (App registrations > New): allow personal accounts, add the platform "Mobile and desktop" with the redirect `ca.itsraiden.bramble.mail://signin`, and turn on "Allow public client flows". Put its Application (client) ID in `gradle.properties` as `bramble.microsoft=...` and build again. Until then the Outlook page says it isn't ready. Never use another app's number.

## Bluesky

Replies, mentions, quotes, likes, reposts and follows arrive in the Hub, and can be answered from there. Posts can have four pictures, with descriptions. It also signs in with an app password, and won't take your main one.

## Code

`Line.kt` talks to a mail server, `Post.kt` is what the screens use, `Store.kt` keeps it all on the phone, `Sky.kt` is Bluesky, `Push.kt` waits for new mail, and `HubMail` in `Notes.kt` is what the Hub reads (`HubPost.kt` in `rom/source/vendor/bramble/system`). The tests run a real mail server: `gradle :mail:testDebugUnitTest`. After a release build, copy `mail/build/outputs/apk/release/mail-release.apk` to `rom/source/vendor/bramble/BrambleMail.apk`.
