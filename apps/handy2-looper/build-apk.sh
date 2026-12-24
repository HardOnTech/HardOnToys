#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
bash ./gradlew testDebugUnitTest lintDebug assembleDebug "$@"
mkdir -p dist
cp build/outputs/apk/debug/Handy2Looper-debug.apk dist/handy2-looper.apk
echo "APK ready at $PWD/dist/handy2-looper.apk"
