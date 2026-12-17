# Building the ROM

This builds Bramble's own Android for the Titan Pocket: LineageOS 23.2 (Android 16) with roge-rm's device support, our changes, and Bramble signed as part of the system.

`system`, `product` and the recovery are built. The kernel and vendor partition stay as they are in [roge-rm's release](https://github.com/roge-rm/titan-pocket-lineage), which has to be on the phone already.

## In the cloud

It needs about 64 GB of RAM and 450 GB of disk, so `cloud.sh` rents a computer from Google. In [Cloud Shell](https://shell.cloud.google.com), signed in to your own account:

    gcloud config set project YOUR-PROJECT-ID
    git clone https://github.com/Raidenplays/Bramble && cd Bramble/rom/source
    bash cloud.sh start

Then `status`, `get` when it's done, and `delete` to stop paying for the computer. It turns itself off when the build ends, and after 24 hours regardless. The disk still costs money while the computer is off.

## On your own computer

    WORK=/big/disk ./build.sh

## Keys

The first build makes signing keys. A phone only accepts updates signed with the same ones, so keep `keys.tar` somewhere safe, and never share or commit it.

## Changing Android

So far: the notification shade, quick settings and volume popup are taken out of SystemUI, since Bramble replaces them, and the PIN keys are flat.

Put numbered patches in `patches/`. `vendor/bramble/` is what gets added to the system.

Moving to this ROM from roge-rm's erases the phone once, because the signing keys are different. It hasn't been built or started on a phone yet.

## Updates over Wi-Fi

`pack` makes two files. `BrambleOS-VERSION-titan_pocket.zip` is for installing from a PC. `BrambleOS-VERSION-update.zip` is for phones that already have BrambleOS: the Updates app downloads it, recovery checks that it's signed with our key, and it replaces system, product and recovery. Apps and files stay.

To publish one:

1. Change `BRAMBLE_OS_VERSION` in `patches/0104-brambleos-version.patch`, build, and try the update on a phone first. From recovery: Apply update, then Choose from sdcard or Apply from ADB.
2. Make a release called `vVERSION` on GitHub and add `BrambleOS-VERSION-update.zip` to it.
3. Put `out/titan_pocket.json` in `updates/` on `main`. Phones look there, so nothing is offered until this step.

There's one copy of the system on this phone, so a bad update means going back to a PC. Always do step 1.

## Recovery

`vendor/bramble/recovery` is the menu, its pictures (`make_res.py`) and the guard. The rest is LineageOS's recovery as it is. After each start the phone compares its recovery with the copy in the system and puts ours back if it's different. `adb shell setprop persist.bramble.keep_recovery 0` turns that off.
