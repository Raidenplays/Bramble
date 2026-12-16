# Building the ROM

This builds Bramble's own Android for the Titan Pocket: LineageOS 23.2 (Android 16) with roge-rm's device support, our changes, and Bramble signed as part of the system.

Only `system` and `product` are built. The kernel, recovery and vendor partition stay as they are in [roge-rm's release](https://github.com/roge-rm/titan-pocket-lineage), which has to be on the phone already.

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

Updater settings still point at roge-rm's releases. Don't install those updates over this ROM.
