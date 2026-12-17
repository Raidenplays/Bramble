#!/bin/bash
# messenger.sh THE.aar Messenger.apk: puts Firefox's engine into the app, uncompressed as Android wants it. The ROM signs it after.
set -euo pipefail
unzip -Z1 "$2" AndroidManifest.xml >/dev/null || { echo "Not an app: $2" >&2; exit 1; }
aar="$(realpath "$1")"; apk="$(realpath "$2")"; t="$(mktemp -d)"; trap 'rm -rf "$t"' EXIT
unzip -q "$aar" 'jni/arm64-v8a/*' assets/omni.ja -d "$t"; mkdir "$t/lib"; mv "$t/jni/arm64-v8a" "$t/lib/"
cd "$t"; zip -q -0 -X -r "$apk" lib assets/omni.ja
[ "$(unzip -Z1 "$apk" | grep -cE '^(lib/arm64-v8a/lib(xul|mozglue)\.so|assets/omni\.ja)$')" = 3 ] || { echo 'The engine did not go into Messenger' >&2; exit 1; }
