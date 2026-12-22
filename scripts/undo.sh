#!/usr/bin/env bash
# Makes the frame a Frameo photo frame again. Leaves root and the ADB key alone; see docs/frame.md.
set -euo pipefail

adb shell su 0 pm enable net.frameo.frame # first, so there is always a Home app
adb shell settings delete global ntp_server
adb shell settings delete global ntp_timeout
adb uninstall com.ianeff.wall
adb shell input keyevent KEYCODE_HOME
