Our own changes to Android go here as numbered .patch files, made from the top of the source tree (`a/frameworks/base/...`). They go on after the device ones.

- `0104` names the system: About phone shows `BrambleOS-1.0-<date>`. Change `BRAMBLE_OS_VERSION` there for each release; the ROM file takes its name from it.
- `0105` points Settings' Updater at `updates/titan_pocket.json` on this repo's `main`, instead of roge-rm's feed, whose builds are signed with his keys. An empty list means no updates.
