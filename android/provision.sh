#!/usr/bin/env bash
# Richtet einen Rahmen per USB-ADB ein: App installieren, Bildschirm-Zeitsperre setzen, Zugangsdaten übergeben.
# Aufruf (Passwort wird abgefragt, wenn FRAME_PASSWORD nicht gesetzt ist):
#   android/provision.sh https://rahmen.example.org oma-opa
# Voraussetzung: USB-Debugging am Rahmen an, "adb devices" zeigt genau ein Gerät.
set -euo pipefail
cd "$(dirname "$0")"

url="${1:?Basis-URL fehlt, z. B. https://rahmen.example.org}"
id="${2:?Geräte-ID fehlt, z. B. oma-opa}"
apk="$(ls app/build/outputs/apk/debug/bilderrahmen-*.apk 2>/dev/null | head -1 || true)"
[ -n "$apk" ] || { echo "Keine APK gefunden; zuerst android/build.sh ausführen" >&2; exit 1; }

if [ -z "${FRAME_PASSWORD:-}" ]; then
  read -rsp "Passwort für $id (FRAME_PASSWORD_${id^^} auf dem NAS): " FRAME_PASSWORD
  echo
fi

echo "== App installieren ($apk)"
adb install -r "$apk"

echo "== Bildschirm-Zeitsperre 60 s (nachts geht das Display damit aus; tagsüber hält die App es an)"
adb shell settings put system screen_off_timeout 60000

echo "== Zugangsdaten setzen"
# Das Passwort steht nur kurz in der Befehlszeile der ADB-Shell; die App speichert es privat
result="$(adb shell am broadcast -a de.tomat3.bilderrahmen.CONFIGURE -n de.tomat3.bilderrahmen/.ConfigReceiver \
  --es url "$url" --es id "$id" --es password "'$FRAME_PASSWORD'" | tail -1)"
echo "$result"
case "$result" in *"result=1"*) ;; *) exit 1 ;; esac

echo "== App starten"
adb shell am start -n de.tomat3.bilderrahmen/.MainActivity >/dev/null
echo "Fertig. Log: adb logcat -s bilderrahmen"
