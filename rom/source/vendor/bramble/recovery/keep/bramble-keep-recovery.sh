#!/system/bin/sh
# Puts Bramble's recovery back if something has replaced it. Runs once after each start, as init.
# To keep another recovery on purpose:  adb shell setprop persist.bramble.keep_recovery 0
ours=/system_ext/etc/bramble-recovery.img
there=/dev/block/by-name/recovery
say() { log -t BrambleRecovery "$*"; }

[ "$(getprop persist.bramble.keep_recovery)" = 0 ] && { say 'Turned off'; exit 0; }
[ -b "$there" ] && [ -s "$ours" ] || { say 'Nothing to check'; exit 0; }
size="$(stat -c %s "$ours")"
# A boot image starts with this. Never write anything else.
[ "$(head -c 8 "$ours")" = 'ANDROID!' ] && [ "$size" -le "$(blockdev --getsize64 "$there")" ] || { say 'The copy in the system is not usable'; exit 1; }
sum() { head -c "$size" "$1" | sha256sum | cut -d ' ' -f 1; }
want="$(sum "$ours")"; have="$(sum "$there")"
[ "$have" = "$want" ] && { say 'In place'; exit 0; }
say "Replaced by something else ($have). Putting it back."
dd if="$ours" of="$there" bs=1048576 conv=fsync 2>/dev/null
# Read it from the storage again, not from memory.
blockdev --flushbufs "$there"
[ "$(sum "$there")" = "$want" ] && say 'Back in place' || { say 'It did not write correctly'; exit 1; }
