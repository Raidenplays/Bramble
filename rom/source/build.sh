#!/bin/bash
# Builds Bramble's system and product images from LineageOS source, for the Titan Pocket.
# Needs 64-bit Ubuntu, 64 GB of RAM and 450 GB of disk. Can be stopped and run again: finished steps are skipped.
#   ./build.sh              everything
#   ./build.sh STEP...      just these: deps sync keys inputs patch build pack, or sysui for SystemUI alone
set -euo pipefail
trap 'echo "STOPPED at line $LINENO: $BASH_COMMAND" >&2' ERR; set -E
HERE="$(cd "$(dirname "$0")" && pwd)"; . "$HERE/config.sh"
WORK="${WORK:-/work}"; SRC="$WORK/android"; KEYS="${KEYS:-$WORK/keys}"; IN="$WORK/inputs"; DEST="$WORK/out"  # not OUT: Android's own setup uses that name and would change ours
PROP="$SRC/vendor/unihertz/titan_pocket/proprietary"
say() { printf '\n== %s  %s\n' "$(date +%H:%M)" "$*"; }
check() { echo "$2  $1" | sha256sum -c --quiet - || { echo "Wrong file: $1" >&2; exit 1; }; }
fetch() { mkdir -p "$(dirname "$3")"; [ -f "$3" ] || { curl -fL --retry 5 -o "$3.part" "$1"; mv "$3.part" "$3"; }; check "$3" "$2"; }

deps() {
    say 'Installing build tools'
    sudo DEBIAN_FRONTEND=noninteractive apt-get update -qq
    sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq bc bison build-essential ccache curl flex g++-multilib gcc-multilib git git-lfs gnupg gperf \
        imagemagick lib32readline-dev lib32z1-dev libelf-dev libssl-dev libxml2 libxml2-utils lz4 lzop protobuf-compiler python3 python3-protobuf python3-pil python3-cairocffi rsync brotli \
        squashfs-tools xsltproc zip unzip zlib1g-dev e2fsprogs openssl >/dev/null
    if ! command -v repo >/dev/null; then sudo curl -sfL -o /usr/local/bin/repo https://storage.googleapis.com/git-repo-downloads/repo; sudo chmod 755 /usr/local/bin/repo; fi
    git config --global user.name >/dev/null || git config --global user.name bramble-builder
    git config --global user.email >/dev/null || git config --global user.email bramble-builder@localhost
    # Ubuntu 24.04 blocks the sandbox Android's build runs in.
    if [ -e /proc/sys/kernel/apparmor_restrict_unprivileged_userns ]; then sudo sysctl -qw kernel.apparmor_restrict_unprivileged_userns=0; fi
}

sync() {
    # Once it's all here it stays put. Syncing again over patched files fails, and newer source would mean building it all again.
    if [ -f "$WORK/manifest.xml" ] && [ "${RESYNC:-0}" != 1 ]; then say 'Source already downloaded'; return; fi
    say "Downloading $LINEAGE_BRANCH. This is the long download."
    mkdir -p "$SRC/.repo/local_manifests"; cd "$SRC"
    [ -d .repo/manifests ] || repo init -q -u https://github.com/LineageOS/android.git -b "$LINEAGE_BRANCH" --git-lfs --no-clone-bundle --depth=1 </dev/null
    cat > .repo/local_manifests/bramble.xml <<X
<?xml version="1.0" encoding="UTF-8"?>
<manifest>
  <project path="device/unihertz/titan_pocket" name="$DEVICE_REPO" remote="github" revision="$DEVICE_REV" clone-depth="1" />
  <project path="kernel/unihertz/mt6771" name="$KERNEL_REPO" remote="github" revision="$KERNEL_REV" clone-depth="1" />
</manifest>
X
    local n; for n in 1 2 3 4 5; do
        if repo sync -c -j8 --no-tags --no-clone-bundle --force-sync --optimized-fetch $([ "${RESYNC:-0}" = 1 ] && echo --force-checkout) -q </dev/null; then repo manifest -r -o "$WORK/manifest.xml"; return; fi
        say "Download interrupted, try $n of 5"; sleep 60
    done; return 1
}

# Our own signing keys, made once. A ROM can only be updated by one signed with the same keys, so they must be kept.
keys() {
    mkdir -p "$KEYS"; chmod 700 "$KEYS"
    local mk="${MAKE_KEY:-$SRC/development/tools/make_key}" k
    for k in releasekey platform shared media networkstack sdk_sandbox bluetooth nfc cyngn-app testcert verity; do
        [ -f "$KEYS/$k.pk8" ] && [ -f "$KEYS/$k.x509.pem" ] && continue
        # It asks for a password (blank is none), and always ends with an error code.
        (cd "$KEYS" && printf '\n' | bash "$mk" "$k" '/CN=Bramble/O=Bramble ROM/C=CA' >/dev/null 2>&1) || true
        [ -f "$KEYS/$k.pk8" ] && [ -f "$KEYS/$k.x509.pem" ] || { echo "Could not make key $k" >&2; return 1; }
    done
    ln -sf releasekey.pk8 "$KEYS/testkey.pk8"; ln -sf releasekey.x509.pem "$KEYS/testkey.x509.pem"
    local to="$SRC/vendor/lineage-priv/keys"; rm -rf "$to"; mkdir -p "$to"; cp -a "$KEYS"/. "$to/"
    # The second line matters: without it Android's security policy expects Bluetooth to be signed with Google's test key, and won't start ours.
    printf '%s\n' 'PRODUCT_DEFAULT_DEV_CERTIFICATE := vendor/lineage-priv/keys/testkey' 'PRODUCT_MAINLINE_BLUETOOTH_SEPOLICY_DEV_CERTIFICATES := vendor/lineage-priv/keys' > "$to/keys.mk"
    say 'Signing keys ready'
}

# The closed parts, taken out of the release the phone already runs. Nothing here is ours to share separately.
inputs() {
    say 'Collecting the phone-specific parts'
    mkdir -p "$IN" "$PROP/dtb"; local z="${BASE_ZIP:-$IN/base.zip}"
    [ -f "$z" ] || curl -fL --retry 5 -o "$z" "$BASE_URL"
    check "$z" "$BASE_SHA"
    [ -f "$IN/system.img" ] && [ -f "$IN/boot.img" ] || unzip -o -q -j "$z" '*/images/system.img' '*/images/boot.img' -d "$IN"
    # It's stored sparse, which debugfs can't read.
    python3 "$HERE/unsparse.py" "$IN/system.img" "$IN/system.raw"
    grab() { debugfs -R "dump $1 $2" "$IN/system.raw" 2>/dev/null; [ -s "$2" ] || { echo "Missing in the release: $1" >&2; exit 1; }; }
    grab /system/framework/mediatek-ims-base.jar "$PROP/mediatek-ims-base.jar"; check "$PROP/mediatek-ims-base.jar" "$IMS_JAR_SHA"
    grab /system/apex/com.android.vndk.v30.apex "$PROP/com.android.vndk.v30.apex"; check "$PROP/com.android.vndk.v30.apex" "$VNDK_SHA"
    grab /system/system_ext/priv-app/ImsService/ImsService.apk "$PROP/ImsService.apk"
    python3 "$HERE/unboot.py" "$IN/boot.img" "$PROP"
    # The vendor partition on the phone is left alone, so the build only needs something in its place.
    [ -f "$PROP/vendor.img" ] || { truncate -s 8M "$PROP/vendor.img"; mke2fs -q -t ext4 -F "$PROP/vendor.img"; }
    [ -f "$PROP/pocket_vendor_overlay.zip" ] || python3 -c "import zipfile,sys; zipfile.ZipFile(sys.argv[1],'w').writestr('unused','')" "$PROP/pocket_vendor_overlay.zip"
    cp "$HERE/vendor/unihertz/Android.bp" "$HERE/vendor/unihertz/titan_pocket-vendor.mk" "$PROP/../"
}

# Puts Magisk into a copy of the phone's boot image, with Magisk's own script. Nothing but the start-up files in it may change.
rooted_boot() {
    local z="$1" plain="$2" to="$3" w; w="$(mktemp -d)"; mkdir "$w/a" "$w/b" "$w/m"
    unzip -q -j "$z" assets/boot_patch.sh assets/util_functions.sh assets/stub.apk lib/arm64-v8a/libmagisk.so lib/arm64-v8a/libmagiskinit.so lib/arm64-v8a/libinit-ld.so -d "$w/m"
    unzip -p "$z" lib/x86_64/libmagiskboot.so > "$w/magiskboot"; chmod +x "$w/magiskboot"; cp "$w/magiskboot" "$w/m/"
    (cd "$w/m"; mv libmagisk.so magisk; mv libmagiskinit.so magiskinit; mv libinit-ld.so init-ld; cp "$plain" in.img
     KEEPVERITY=true KEEPFORCEENCRYPT=true bash ./boot_patch.sh in.img) > "$w/log" 2>&1 || { cat "$w/log" >&2; return 1; }
    (cd "$w/a"; "$w/magiskboot" unpack "$plain" >/dev/null 2>&1); (cd "$w/b"; "$w/magiskboot" unpack "$w/m/new-boot.img" >/dev/null 2>&1)
    local r=0 n; (cd "$w/b"; "$w/magiskboot" cpio ramdisk.cpio test >/dev/null 2>&1) || r=$?
    [ "$r" = 1 ] || { echo 'Magisk did not end up in the boot image' >&2; return 1; }
    for n in kernel dtb; do cmp "$w/a/$n" "$w/b/$n" || return 1; done
    [ "$(stat -c %s "$plain")" = "$(stat -c %s "$w/m/new-boot.img")" ] || { echo 'The boot image with Magisk is a different size' >&2; return 1; }
    cp "$w/m/new-boot.img" "$to"; rm -r "$w"
}

patched=(frameworks/base frameworks/av frameworks/minikin external/unicode system/sepolicy packages/inputmethods/LatinIME packages/apps/FMRadio packages/modules/Bluetooth packages/modules/Permission lineage-sdk packages/apps/Aperture packages/apps/Settings packages/apps/Dialer packages/apps/Contacts packages/apps/Messaging packages/apps/Etar packages/apps/DeskClock packages/apps/ExactCalculator packages/apps/DocumentsUI packages/apps/Glimpse packages/apps/Recorder packages/apps/Twelve packages/apps/Jelly packages/apps/AudioFX packages/apps/Camelot packages/apps/Updater packages/apps/LineageParts packages/apps/Seedvault packages/apps/SetupWizard external/setupdesign external/setupcompat vendor/lineage device/unihertz/titan_pocket)
patch() {
    say 'Patches'
    cd "$SRC"; local p f now; now="$(find "$SRC/device/unihertz/titan_pocket/pocket/patches/android" "$HERE/patches" -name '*.patch' -print0 | sort -z | xargs -0 cat "$HERE/everywhere.py" | sha256sum)"
    # Putting the same patches on again would only make the build redo work.
    if [ "$(cat "$WORK/patched" 2>/dev/null)" != "$now" ]; then
    rm -f "$WORK/patched"
    for p in "${patched[@]}"; do git -C "$p" reset -q --hard; git -C "$p" clean -qfd; done
    # The first one is for roge-rm's own audit build only.
    for f in device/unihertz/titan_pocket/pocket/patches/android/*.patch "$HERE"/patches/*.patch; do
        case "$f" in */0001-deduplicate-*|*'*.patch') continue ;; esac
        # Not a git folder itself, so plain patch rather than git apply.
        command patch -p1 -s -N --no-backup-if-mismatch < "$f" || { echo "Does not apply: $f" >&2; return 1; }
        echo "  $(basename "$f")"
    done
    python3 "$HERE/everywhere.py" "$SRC"
    echo '$(call inherit-product, vendor/bramble/bramble.mk)' >> device/unihertz/titan_pocket/lineage_titan_pocket.mk
    echo "$now" > "$WORK/patched"
    fi
    grep -q TARGET_BOOTANIMATION device/unihertz/titan_pocket/BoardConfig.mk || printf '%s\n' 'TARGET_SCREEN_WIDTH := 720' 'TARGET_SCREEN_HEIGHT := 720' 'TARGET_BOOTANIMATION := vendor/bramble/bootanimation.zip' >> device/unihertz/titan_pocket/BoardConfig.mk
    rm -rf vendor/bramble; cp -Rp "$HERE/vendor/bramble" vendor/bramble
    cp -Rp "$HERE/../overlay" vendor/bramble/switcher
    # The recovery goes in the system too, so the phone can put it back. The build step replaces this with the real one.
    if [ -f "$WORK/recovery.img" ]; then cp -p "$WORK/recovery.img" vendor/bramble/recovery/recovery.img; else echo 'not built yet' > vendor/bramble/recovery/recovery.img; fi
    fetch "$ENGINE_URL" "$ENGINE_SHA" "$IN/engine-$ENGINE_VERSION.aar"; bash "$HERE/messenger.sh" "$IN/engine-$ENGINE_VERSION.aar" vendor/bramble/Messenger.apk
    fetch "$MICROG_REPO/com.google.android.gms-$MICROG_VERSION.apk" "$MICROG_SHA" "$IN/microg-$MICROG_VERSION.apk"; cp "$IN/microg-$MICROG_VERSION.apk" vendor/bramble/microg/MicroG.apk
    fetch "$MICROG_REPO/com.android.vending-$COMPANION_VERSION.apk" "$COMPANION_SHA" "$IN/companion-$COMPANION_VERSION.apk"; cp "$IN/companion-$COMPANION_VERSION.apk" vendor/bramble/microg/MicroGCompanion.apk
    fetch "$MAGISK_URL" "$MAGISK_SHA" "$IN/magisk-$MAGISK_VERSION.apk"; cp "$IN/magisk-$MAGISK_VERSION.apk" vendor/bramble/root/Magisk.apk
    cp "$IN/boot.img" vendor/bramble/root/boot.img; rooted_boot "$IN/magisk-$MAGISK_VERSION.apk" "$IN/boot.img" vendor/bramble/root/boot-root.img
    cp -p "$HERE/../files/etc/permissions/privapp-ca.itsraiden.bramble.xml" "$HERE/../files/etc/sysconfig/ca.itsraiden.bramble.xml" vendor/bramble/
    if [ ! -f "$WORK/boot/bootanimation.zip" ] || [ "$HERE/bootanimation/make.py" -nt "$WORK/boot/bootanimation.zip" ]; then python3 "$HERE/bootanimation/make.py" "$WORK/boot"; rm -f "$WORK"/boot/f*.png; fi
    cp -p "$WORK/boot/bootanimation.zip" vendor/bramble/
    # Our system font, emoji and flags. Android's own files are replaced, so every app gets them and nothing has to be told
    # a new name. LineageOS has one more, which Settings and other new screens use. Android keeps a few versions of each side by side and picks one, so all of them become ours.
    local name ours f n
    for name in roboto-fonts/font/:Roboto-Regular:BrambleSans noto-fonts/emoji-compat/font/:Noto-COLRv1-noflags:BrambleEmoji noto-fonts/emoji-compat/font/:NotoColorEmoji-flagsonly:BrambleFlags google-fonts/google-sans-flex:GoogleSansFlex-Regular:BrambleSans; do
        ours="vendor/bramble/fonts/${name##*:}.ttf"; n=0; f="${name#*:}"; f="${f%:*}.ttf"
        for f in "$SRC/external/${name%%:*}"*/"$f"; do
            [ -f "$f" ] || continue; n=$((n + 1))
            cmp -s "$ours" "$f" || cp "$ours" "$f"
        done
        [ $n -gt 0 ] || { echo "Android's font is not where it was: $name" >&2; return 1; }
    done
}

build() {
    say 'Building. Several hours the first time.'
    cd "$SRC"; export POCKET_ENGINEERING_BUILD=true POCKET_IMS=true POCKET_IMS_FIDO_VOLTE=true
    export USE_CCACHE=1 CCACHE_EXEC=/usr/bin/ccache CCACHE_DIR="$WORK/ccache"; ccache -M 40G >/dev/null
    set +eu; . build/envsetup.sh >/dev/null; lunch "lineage_titan_pocket-$LINEAGE_RELEASE-userdebug"; local r=$?; set -eu
    [ $r = 0 ] || return 1
    set +u; m recoveryimage; set -u
    local p="$SRC/out/target/product/titan_pocket"
    [ "$(head -c 8 "$p/recovery.img")" = 'ANDROID!' ] || { echo 'recovery.img is not a boot image' >&2; return 1; }
    # Copied only when it changed, so an unchanged recovery doesn't mean building the system again.
    cmp -s "$p/recovery.img" vendor/bramble/recovery/recovery.img || { cp "$p/recovery.img" vendor/bramble/recovery/recovery.img; cp -p vendor/bramble/recovery/recovery.img "$WORK/recovery.img"; }
    set +u; m systemimage productimage; m updater; set -u
    # The tool that installs updates goes in the update, not in the system.
    cp "$p/obj/EXECUTABLES/updater_intermediates/updater" "$WORK/updater"; rm -f "$p/system/bin/updater"
}

# Only SystemUI, for trying a change to it without the whole ROM. Android accepts it as an update because the keys match.
sysui() {
    say 'Building SystemUI on its own'
    cd "$SRC"; export POCKET_ENGINEERING_BUILD=true POCKET_IMS=true POCKET_IMS_FIDO_VOLTE=true
    export USE_CCACHE=1 CCACHE_EXEC=/usr/bin/ccache CCACHE_DIR="$WORK/ccache"
    set +eu; . build/envsetup.sh >/dev/null; lunch "lineage_titan_pocket-$LINEAGE_RELEASE-userdebug"; local r=$?; set -eu
    [ $r = 0 ] || return 1
    set +u; m SystemUI apksigner; set -u
    local a="$SRC/out/target/product/titan_pocket/system/system_ext/priv-app/SystemUI/SystemUI.apk"; [ -f "$a" ] || a="$SRC/out/target/product/titan_pocket/system_ext/priv-app/SystemUI/SystemUI.apk"
    "$SRC"/out/host/linux-x86/bin/apksigner verify --print-certs "$a" | tr 'A-F' 'a-f' | grep -q "$(fingerprint < "$KEYS/platform.x509.pem" | sed 's/.*=//; s/://g' | tr 'A-F' 'a-f')" || { echo 'SystemUI is not signed with our key' >&2; return 1; }
    mkdir -p "$DEST"; cp "$a" "$DEST/Bramble-SystemUI.apk"; say "Done: $DEST/Bramble-SystemUI.apk"
}

fingerprint() { openssl x509 -noout -fingerprint -sha256; }
signed_by_us() {
    local ours theirs; ours="$(fingerprint < "$KEYS/platform.x509.pem")"
    theirs="$(unzip -p "$1" 'META-INF/*.RSA' | openssl pkcs7 -inform DER -print_certs | fingerprint)"
    [ -n "$theirs" ] && [ "$ours" = "$theirs" ]
}

# Android only starts Bluetooth, NFC and a few others if its security policy lists the key they're signed with.
policy_knows_our_keys() {
    local k hex bad=0 all; all="$(tr 'A-F' 'a-f' < "$1")"
    for k in platform sdk_sandbox bluetooth media networkstack nfc; do
        hex="$(openssl x509 -in "$KEYS/$k.x509.pem" -outform DER | od -An -v -tx1 | tr -d ' \n')"
        case "$all" in *"$hex"*) ;; *) echo "The security policy does not know our $k key" >&2; bad=1 ;; esac
    done
    return $bad
}

pack() {
    say 'Packing'
    local p="$SRC/out/target/product/titan_pocket" v; v="$(sed -n 's/^BRAMBLE_OS_VERSION := //p' "$SRC/vendor/lineage/config/version.mk")"; mkdir -p "$DEST"; cd "$p"
    # Signed with anything but our own key, the phone won't start.
    signed_by_us system/framework/framework-res.apk || { echo 'framework-res is not signed with our key' >&2; return 1; }
    policy_knows_our_keys system/etc/selinux/plat_mac_permissions.xml || return 1
    # What the phone puts back has to be exactly what the update writes.
    local r=vendor/bramble/recovery/recovery.img; cmp "$SRC/$r" system/system_ext/etc/bramble-recovery.img
    rm -f "$DEST/BrambleOS-$v-titan_pocket.zip"; cp "$SRC/$r" "$DEST/recovery.img"; cp "$IN/boot.img" "$DEST/boot.img"; (sha256sum system.img product.img; cd "$DEST"; sha256sum recovery.img boot.img) > "$DEST/SHA256SUMS"
    zip -q -j "$DEST/BrambleOS-$v-titan_pocket.zip" system.img product.img "$DEST/recovery.img" "$DEST/boot.img" "$DEST/SHA256SUMS" "$WORK/manifest.xml"
    say 'Making the update'
    prop() { sed -n "s/^$1=//p" system/build.prop | head -n 1; }
    python3 "$HERE/ota.py" --system system.img --product product.img --recovery "$DEST/recovery.img" --updater "$WORK/updater" --key "$KEYS/releasekey" --version "$v" \
        --date "$(prop ro.build.date.utc)" --patch-level "$(prop ro.build.version.security_patch)" --vendor-bytes "$VENDOR_BYTES" --super-bytes "$SUPER_BYTES" "$DEST/BrambleOS-$v-update.zip"
    say "Done: $DEST/BrambleOS-$v-titan_pocket.zip for a PC, and BrambleOS-$v-update.zip for phones that have BrambleOS"
}

if [ $# = 0 ]; then set -- deps sync keys inputs patch build pack; fi
for s in "$@"; do case "$s" in deps|sync|keys|inputs|patch|build|sysui|pack) "$s" ;; *) echo "No such step: $s" >&2; exit 2 ;; esac; done
