# Bramble World

BrambleOS's app store. It is [Aurora Store](https://gitlab.com/AuroraOSS/AuroraStore) 4.8.6, by Rahul Kumar Patel and the Aurora OSS contributors, with a new look, a Home page, a BB10-style action bar and a new name. Changed by ItsRaiden, December 2026.

`bramble-world.patch` is every change, and `build.sh` gets Aurora's source, applies it and builds it.

Licensed under the GPL, version 3 or later (see `LICENSE`), like Aurora Store. This covers everything in this folder and the built app.

Not made, supported or approved by Aurora OSS, Google or BlackBerry. Please don't report its bugs to Aurora OSS.

- It identifies itself by its own name to Aurora's anonymous login service, which may choose not to serve it. Settings can point it at another token dispenser.
- Aurora's self-update is off, because that feed only has Aurora's own builds.
