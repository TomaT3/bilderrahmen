#!/usr/bin/env bash
# Baut die App im Container (kein lokales JDK/SDK nötig), führt Tests und Lint aus.
# Ergebnis: android/app/build/outputs/apk/debug/bilderrahmen-<version>.apk
#
# Das Volume bilderrahmen-android hält den Debug-Signaturschlüssel. Updates per "adb install -r" gehen nur mit
# demselben Schlüssel; von einem anderen Rechner aus muss die App vorher deinstalliert und neu eingerichtet werden.
set -euo pipefail
cd "$(dirname "$0")"
here="$(pwd -W 2>/dev/null || pwd)"
[ $# -gt 0 ] || set -- testDebugUnitTest lintDebug assembleDebug
MSYS_NO_PATHCONV=1 docker run --rm \
  -v "$here:/work" -w /work \
  -v bilderrahmen-gradle:/root/.gradle \
  -v bilderrahmen-android:/root/.android \
  ghcr.io/cirruslabs/android-sdk:35 \
  ./gradlew --no-daemon "$@"
