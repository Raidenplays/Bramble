#!/system/bin/sh
# Turns root access on and off by swapping the phone's boot image for one with Magisk in it, and back.
# Both images come with BrambleOS. Settings restarts the phone afterwards.
#   sys.bramble.root    off, on, other (not a boot image we know), working, done, failed (nothing changed) or
#                       broken (the boot image is no good, so the phone must not restart)
here=${BRAMBLE_ROOT_FILES:-/system_ext/etc/bramble-root}
there=${BRAMBLE_ROOT_BOOT:-/dev/block/by-name/boot}
plain=$here/bramble-boot.img; rooted=$here/bramble-boot-root.img
say() { log -t BrambleRoot "$*"; }
tell() { setprop sys.bramble.root "$1"; }
sum() { sha256sum < "$1" | cut -d ' ' -f 1; }
fail() { say "$*"; tell failed; exit 1; }

# A boot image starts with this, and fills the whole partition. Never write anything else.
usable() { [ "$(head -c 8 "$1")" = 'ANDROID!' ] && [ "$(stat -c %s "$1")" = "$(blockdev --getsize64 "$there")" ]; }
write() {
    dd if="$1" of="$there" bs=1048576 conv=fsync 2>/dev/null
    # Read it from the storage again, not from memory.
    blockdev --flushbufs "$there"
    [ "$(sum "$there")" = "$2" ]
}

state() {
    have="$(sum "$there")"
    if [ "$have" = "$(sum "$plain")" ]; then echo off
    # Magisk changes its own part when it updates itself, so then it no longer matches ours.
    elif [ "$have" = "$(sum "$rooted")" ] || [ "$(getprop persist.bramble.root)" = 1 ]; then echo on
    else echo other; fi
}

[ -b "$there" ] || [ -n "$BRAMBLE_ROOT_BOOT" ] || { say 'No boot partition'; tell other; exit 0; }
usable "$plain" && usable "$rooted" || { say 'The images in the system are not usable'; tell other; exit 1; }
now="$(state)"

case "$1" in
check) say "Root is $now"; tell "$now" ;;
on|off)
    # After a write that went wrong, either image is better than what's there now.
    again=; [ "$(getprop sys.bramble.root.bad)" = 1 ] && again=1
    tell working
    if [ "$1" = on ]; then
        # Only ever from the boot image BrambleOS was made for. Any other one may not start with ours in its place.
        [ "$now" = off ] || [ -n "$again" ] || fail "Not turning root on: it is $now"
        to=$rooted; back=$plain; keep=1
    else
        [ "$now" = on ] || [ -n "$again" ] || fail "Not turning root off: it is $now"
        to=$plain; back=$rooted; keep=0
    fi
    say "Turning root $1"
    if write "$to" "$(sum "$to")"; then setprop persist.bramble.root "$keep"; setprop sys.bramble.root.bad 0; say 'Written and checked'; tell 'done'; exit 0; fi
    say 'It did not write correctly. Putting the other one back.'
    write "$back" "$(sum "$back")" && fail 'Put back as it was'
    say 'Could not put it back either. Do not restart: flash boot.img from a PC first.'; setprop sys.bramble.root.bad 1; tell broken; exit 1 ;;
*) exit 2 ;;
esac
