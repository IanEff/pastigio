#!/usr/bin/env bash
# Fetches the two Android SDK packages the build needs into .android-sdk (macOS), checks them, and
# points local.properties at them. Downloading them accepts Google's Android SDK license.
set -euo pipefail
cd "$(dirname "$0")/.."

sdk="$PWD/.android-sdk"
base=https://dl.google.com/android/repository

fetch() { # <file> <sha1> <folder to unpack as>
  [ -d "$sdk/$3" ] && return
  local tmp
  tmp="$(mktemp -d)"
  curl -fsS -o "$tmp/$1" "$base/$1"
  echo "$2  $tmp/$1" | shasum -a 1 -c -
  unzip -q "$tmp/$1" -d "$tmp/out"
  mkdir -p "$(dirname "$sdk/$3")"
  mv "$tmp"/out/* "$sdk/$3"
  rm -rf "$tmp"
}

fetch platform-35_r02.zip 0bb560a90a7a2cbd0dd8348224d518b638fe7949 platforms/android-35
fetch build-tools_r36.1_macosx.zip d365b05ca1810ca92b428b92717865ad4188b5e1 build-tools/36.1.0
echo "sdk.dir=$sdk" > local.properties
echo "SDK ready in $sdk"
