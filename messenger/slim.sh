#!/bin/bash
# Puts a built Messenger where the ROM picks it up, without Firefox's engine: that's 180 MB, more than GitHub takes.
# The ROM's build gets the engine from Mozilla and puts it back (rom/source/messenger.sh).
set -euo pipefail; cd "$(dirname "$0")"
to=../rom/source/vendor/bramble/Messenger.apk
cp build/outputs/apk/release/messenger-release.apk "$to"; zip -q -d "$to" 'lib/*' assets/omni.ja; ls -l "$to"
