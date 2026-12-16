#!/bin/bash
# Gets Aurora Store 4.8.6, applies Bramble World's changes and builds it. Needs JDK 21 and ANDROID_HOME.
#   ./build.sh vanilla    an ordinary app        ./build.sh preload    the one built into BrambleOS
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; kind="${1:-vanilla}"; src="$here/build/aurora"; rev=425156ec0f96de17a07e97a3fee2735b54cff172
[ -d "$src" ] || git clone -q --depth 1 -b 4.8.6 https://gitlab.com/AuroraOSS/AuroraStore.git "$src"
cd "$src"; [ "$(git rev-parse HEAD)" = "$rev" ] || { echo 'Not the Aurora Store version this was made for' >&2; exit 1; }
git reset -q --hard; git clean -qfd app; git apply "$here/bramble-world.patch"
./gradlew ":app:assemble${kind^}Release"
ls "$src/app/build/outputs/apk/$kind/release/"*.apk
