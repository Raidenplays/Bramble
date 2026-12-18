# What the ROM is made from. Every version is pinned, so a build can be repeated.
LINEAGE_BRANCH=lineage-23.2
LINEAGE_RELEASE=bp4a
DEVICE_REPO=roge-rm/android_device_unihertz_titan_pocket
DEVICE_REV=4f8ec93b680ff34dd948454592b1a9f24b195dff
KERNEL_REPO=roge-rm/android_kernel_unihertz_mt6771
KERNEL_REV=ba3f06356ffa2fdb0e47e3e4d91da049029d15ab
# The working release our system and product images go on top of.
BASE_URL=https://github.com/roge-rm/titan-pocket-lineage/releases/download/lineage-23.2-20261126-223603/titan-pocket-installer-20261126.zip
BASE_SHA=9968f1dcef24a90bd5b83d3428105c8f546a75ffacb556d46868ef2ac3eaf951
IMS_JAR_SHA=4f64f719da0426cc24e0ed3840520b81378c36ab3f6aa5bc7e5af5d70318fb51
VNDK_SHA=6b11afc6fe900e839e23a65581a516d57729a3a9efabf75ec4ed611ee6c85177

# Firefox's engine, which Messenger runs on. The version has to be the one in messenger/build.gradle.kts.
ENGINE_VERSION=162.0.20261214154921
ENGINE_URL="https://maven.mozilla.org/maven2/org/mozilla/geckoview/geckoview-arm64-v8a/$ENGINE_VERSION/geckoview-arm64-v8a-$ENGINE_VERSION.aar"
ENGINE_SHA=7a020fc4f1a169a89663b1343d4ccc7d7c377f0e1ae504b48417b67926bbdbab

# microG, which answers for Google's services. From microG's own server, signed by them: LineageOS only lets it stand in with that signature.
MICROG_REPO=https://microg.org/fdroid/repo
MICROG_VERSION=252432036
MICROG_SHA=1094fa60ace2367ac52bd08d1bd4f33fa8144ba930e355121b28234b8ebbf382
COMPANION_VERSION=84022636
COMPANION_SHA=3f1bde2f72bca746fbb53b61a32c2a85fcb026f886ee96d6fe9a05de9a6c6d5b

# Magisk, for the root switch in Developer options. Its own release from its own page.
MAGISK_VERSION=30.7
MAGISK_URL="https://github.com/topjohnwu/Magisk/releases/download/v$MAGISK_VERSION/Magisk-v$MAGISK_VERSION.apk"
MAGISK_SHA=e0d32d2123532860f97123d927b1bb86c4e08e6fd8a48bfc6b5bee0afae9ebd5

# What an update has to fit in: the phone's whole space for system, product and vendor, and the part vendor takes.
SUPER_BYTES=4831838208
VENDOR_BYTES=452345856
