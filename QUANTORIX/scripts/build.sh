#!/usr/bin/env bash
set -euo pipefail

if ! command -v gradle >/dev/null 2>&1; then
  echo "Gradle is required. Install Gradle 8.9 or newer and Android SDK platform 35." >&2
  exit 1
fi

gradle --no-daemon testDebugUnitTest assembleDebug
echo "Build completed. Debug APK: app/build/outputs/apk/debug/app-debug.apk"
