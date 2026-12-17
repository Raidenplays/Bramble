#!/usr/bin/env bash
# Signs Bramble's app with the ROM's own key, so it can be tried on a phone that runs the ROM without building a new one.
# Run it in Cloud Shell, where keys.tar is:  bash sign-app.sh
# The key is unpacked to a private folder in memory and gone again when this ends. Nothing is uploaded.
set -euo pipefail
KEYS_TAR="${KEYS_TAR:-$HOME/Bramble/rom/source/keys.tar}"; OUT="${OUT:-$HOME/Bramble-app.apk}"
APK_URL="${APK_URL:-https://raw.githubusercontent.com/Raidenplays/Bramble/next/rom/source/vendor/bramble/Bramble.apk}"
[ -f "$KEYS_TAR" ] || { echo "keys.tar isn't at $KEYS_TAR. If it's somewhere else: KEYS_TAR=/the/path bash sign-app.sh" >&2; exit 1; }
command -v apksigner >/dev/null || { echo 'Getting the signing tool'; sudo apt-get update -qq && sudo apt-get install -y -qq apksigner >/dev/null; }
base=/dev/shm; [ -w "$base" ] || base="${TMPDIR:-/tmp}"
t="$(mktemp -d "$base/sign.XXXXXX")"; chmod 700 "$t"; trap 'rm -rf "$t"' EXIT
tar -xf "$KEYS_TAR" -C "$t" keys/platform.pk8 keys/platform.x509.pem
echo 'Getting the app'; curl -fsSL --retry 3 -o "$t/in.apk" "$APK_URL"
apksigner sign --key "$t/keys/platform.pk8" --cert "$t/keys/platform.x509.pem" --v4-signing-enabled false --out "$t/out.apk" "$t/in.apk"
want="$(openssl x509 -in "$t/keys/platform.x509.pem" -noout -fingerprint -sha256 | cut -d= -f2 | tr -d : | tr A-F a-f)"
apksigner verify --print-certs "$t/out.apk" | grep -q "$want" || { echo 'The signature came out wrong, so nothing was saved.' >&2; exit 1; }
cp "$t/out.apk" "$OUT"; echo "Done: $OUT"; echo 'Use Download in the Cloud Shell menu to get it.'
