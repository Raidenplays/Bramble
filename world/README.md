# Bramble World

BrambleOS's app store. It is [Aurora Store](https://gitlab.com/AuroraOSS/AuroraStore) 4.8.6, by Rahul Kumar Patel and the Aurora OSS contributors, with a new look, a Home page, a BB10-style action bar and a new name. Changed by ItsRaiden, December 2026.

`bramble-world.patch` is every change, and `build.sh` gets Aurora's source, applies it and builds it.

Licensed under the GPL, version 3 or later (see `LICENSE`), like Aurora Store. This covers everything in this folder and the built app.

Not made, supported or approved by Aurora OSS, Google or BlackBerry. Please don't report its bugs to Aurora OSS.

- Anonymous login is off. It belongs to Aurora's own app, and Bramble World says who it really is, so their service turns it away. Sign in with Google instead. `SHOW_ANONYMOUS_LOGIN` in `app/build.gradle.kts` brings the button back, once there's an honest way to use it.
- Aurora's self-update is off, because that feed only has Aurora's own builds.
- Its look comes from `docs/UI.md`. The square switch and the buttons are in `compose/bramble/Controls.kt`, under the same names as the stock ones.
