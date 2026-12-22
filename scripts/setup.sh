#!/usr/bin/env bash
# Builds Heap Wall, installs it on the frame over USB, and makes it the only Home app.
# Safe to run again. scripts/undo.sh reverses it.
#
#   WALL_PASSWORD='...' scripts/setup.sh     # WALL_USER defaults to heap-wall, WALL_URL to the Readout
set -euo pipefail
cd "$(dirname "$0")/.."

: "${WALL_PASSWORD:?set it to the Grafana password of the wall user}"
user="${WALL_USER:-heap-wall}"
url="${WALL_URL:-https://grafana.k8s.cluster.recurse.com/d/rc-readout?kiosk}"

quote() { printf "'%s'" "${1//\'/\'\\\'\'}"; } # for the frame's own shell

model="$(adb shell getprop ro.product.model | tr -d '\r')"
[ "$model" = ZC002 ] || { echo "Expected a ZC002 over USB, found '${model:-nothing}'" >&2; exit 1; }
[[ "$(adb shell su 0 id)" == *uid=0* ]] || { echo "No root on the frame; see docs/frame.md" >&2; exit 1; }

./gradlew --console=plain -q :app:assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk

# Android's own time sync. It skips some boots, and Heap Wall sets the clock on those.
adb shell settings put global ntp_server time.google.com
adb shell settings put global ntp_timeout 5000

adb shell "am start -n com.ianeff.wall/.WallActivity --es url $(quote "$url") \
  --es user $(quote "$user") --es password $(quote "$WALL_PASSWORD")" > /dev/null

# Disabled, never uninstalled, so the frame can go back to showing photos.
adb shell su 0 pm disable-user net.frameo.frame

# Android writes that to disk a few seconds late, and a reboot before then loses it.
sleep 30
echo "Done. The frame boots into $url"
