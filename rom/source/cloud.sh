#!/bin/bash
# Builds the ROM on a rented Google computer. Run it in Google Cloud Shell (shell.cloud.google.com), signed in to your own account.
#   bash cloud.sh start     rent the computer and start the build
#   bash cloud.sh sysui     build only SystemUI, from the branch being worked on, to try on a phone that already has BrambleOS
#   bash cloud.sh status    how it's going
#   bash cloud.sh get       copy the finished ROM and the signing keys to Cloud Shell
#   bash cloud.sh delete    stop paying for the computer. The ROM and keys stay in your storage bucket.
# The computer turns itself off when the build ends, and after 24 hours no matter what.
set -euo pipefail
VM=bramble-build; ZONE="${ZONE:-us-central1-a}"; REGION="${ZONE%-*}"; TYPE="${TYPE:-e2-highmem-8}"
REPO=https://github.com/Raidenplays/Bramble.git
P="$(gcloud config get-value project 2>/dev/null)"; [ -n "$P" ] && [ "$P" != '(unset)' ] || { echo 'Pick a project first: gcloud config set project YOUR-PROJECT-ID'; exit 1; }
B="gs://$P-bramble-rom"
vm() { gcloud compute instances "$@" --zone "$ZONE" --project "$P"; }
quota() { gcloud compute regions describe "$REGION" --project "$P" --format=json | python3 -c "import json,sys; print(int(next((q['limit']-q['usage'] for q in json.load(sys.stdin)['quotas'] if q['metric']=='$1'),0)))"; }

# What the computer does once it's on.
BRANCH="${BRANCH:-main}"; STEPS='inputs patch build pack'; GIVE='/work/out/BrambleOS-*.zip /work/out/titan_pocket.json'
if [ "${1:-}" = sysui ]; then [ "$BRANCH" != main ] || BRANCH=1.2; STEPS='inputs patch sysui'; GIVE=/work/out/Bramble-SystemUI.apk; fi
case "${1:-}" in
start|sysui)
    gcloud services enable compute.googleapis.com storage.googleapis.com --project "$P"
    gcloud storage buckets describe "$B" >/dev/null 2>&1 || gcloud storage buckets create "$B" --project "$P" --location "$REGION" --uniform-bucket-level-access --public-access-prevention
    N="$(gcloud projects describe "$P" --format='value(projectNumber)')"; SA="$N-compute@developer.gserviceaccount.com"
    gcloud storage buckets add-iam-policy-binding "$B" --member "serviceAccount:$SA" --role roles/storage.objectAdmin >/dev/null
    DISK=pd-balanced; [ "$(quota SSD_TOTAL_GB)" -ge 500 ] || { DISK=pd-standard; echo 'Using a slower disk, since this account has a small limit on fast ones.'; }
    cat > /tmp/bramble-start.sh <<S
#!/bin/bash
# Runs as root each time the computer starts.
exec > /var/log/bramble.log 2>&1  # only this run, so an old result can't be mistaken for the new one
export PATH=\$PATH:/snap/bin
id builder >/dev/null 2>&1 || { useradd -m -s /bin/bash builder; echo 'builder ALL=(ALL) NOPASSWD:ALL' > /etc/sudoers.d/builder; }
command -v git >/dev/null || { apt-get update -qq; apt-get install -y -qq git; }
[ -f /swap ] || { fallocate -l 16G /swap; chmod 600 /swap; mkswap /swap; }; swapon /swap 2>/dev/null
mkdir -p /work; chown builder /work
# Exactly what's on GitHub now. If that can't be had, stop, or it would quietly build the old version again.
[ -d /work/Bramble ] || sudo -u builder git clone -q --depth 1 $REPO /work/Bramble
sudo -u builder git -C /work/Bramble fetch -q --depth 1 origin $BRANCH && sudo -u builder git -C /work/Bramble reset -q --hard FETCH_HEAD || { echo BRAMBLE-FAILED: could not get the source; sleep 5; gcloud storage cp -q /var/log/bramble.log $B/build.log; poweroff; exit 1; }
echo "== \$(date) building \$(sudo -u builder git -C /work/Bramble log -1 --format='%h %s')"
sudo -u builder gcloud storage cp $B/keys.tar /work/keys.tar && sudo -u builder tar -C /work -xf /work/keys.tar
( while sleep 120; do tail -c 200000 /var/log/bramble.log > /tmp/l; gcloud storage cp -q /tmp/l $B/build.log; done ) >/dev/null 2>&1 &
sudo -u builder /work/Bramble/rom/source/build.sh deps sync keys && { sudo -u builder tar -C /work -cf /work/keys.tar keys; gcloud storage cp -q /work/keys.tar $B/keys.tar; } &&
  sudo -u builder /work/Bramble/rom/source/build.sh $STEPS && gcloud storage cp -q $GIVE $B/ && echo BRAMBLE-OK || echo BRAMBLE-FAILED
tail -c 400000 /var/log/bramble.log > /tmp/l; gcloud storage cp -q /tmp/l $B/build.log
poweroff
S
    gcloud storage rm "$B/build.log" >/dev/null 2>&1 || true
    if vm describe "$VM" >/dev/null 2>&1; then
        echo 'Starting the same computer again. Finished steps are skipped.'
        vm add-metadata "$VM" --metadata-from-file startup-script=/tmp/bramble-start.sh; vm start "$VM"; exit
    fi
    [ "$1" = start ] || { echo 'There is no build computer. Building SystemUI alone needs the one a full build leaves behind.'; exit 1; }
    vm create "$VM" --machine-type "$TYPE" --image-family ubuntu-2404-lts-amd64 --image-project ubuntu-os-cloud --boot-disk-size 500GB --boot-disk-type "$DISK" \
        --scopes storage-rw,logging-write --max-run-duration 24h --instance-termination-action STOP --metadata-from-file startup-script=/tmp/bramble-start.sh
    echo; echo 'Started. You can close this page. Check on it with: bash cloud.sh status' ;;
status)
    echo "Computer: $(vm describe "$VM" --format='value(status)' 2>/dev/null || echo none)"
    if ! gcloud storage ls "$B/build.log" >/dev/null 2>&1; then echo 'No log yet. Last lines from the computer itself:'; gcloud compute instances get-serial-port-output "$VM" --zone "$ZONE" --project "$P" 2>/dev/null | tail -n 15; exit; fi
    gcloud storage cat "$B/build.log" 2>/dev/null | tr '\r' '\n' | tail -n "${2:-15}" || echo 'No log yet. It shows up a few minutes after starting.' ;;
get)
    gcloud storage ls "$B/"; gcloud storage cp "$B/keys.tar" .
    # Cloud Shell only has 5 GB, so just the newest one for a PC, with older ones cleared out of here first. They're all still in the bucket.
    if [ "${2:-}" = sysui ]; then gcloud storage cp "$B/Bramble-SystemUI.apk" .; exit; fi
    new="$(gcloud storage ls "$B/BrambleOS-*titan_pocket.zip" | grep 'gs://' | sort -V | tail -n 1)"; [ -n "$new" ] || { echo 'No finished ROM in the bucket yet.'; exit 1; }
    # By version, not by date: each build hands in the older zips again, so an old one can have the newest date.
    for f in Bramble*.zip; do [ ! -f "$f" ] || [ "$f" = "$(basename "$new")" ] || rm -f "$f"; done
    gcloud storage cp "$new" .; echo "Got $(basename "$new")"
    echo 'Now use Download in the Cloud Shell menu. keys.tar is private: keep a copy and never share it.' ;;
delete)
    vm delete "$VM"; echo "The computer and its disk are gone. Your ROM and keys are still in $B" ;;
*) sed -n '2,9p' "$0" ;;
esac
