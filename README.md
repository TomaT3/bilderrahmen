# bilderrahmen

Ein digitaler Bilderrahmen zeigt **einmal am Tag ein zufälliges Foto** aus „seinem“ Album in Synology Photos. Das Repo
enthält zwei Teile:

- den **Dienst** für das Synology-NAS (Python/FastAPI): Er wählt das Foto aus und bereitet es fertig für das Display auf;
- die **App** für den Rahmen ([android/](android/), Kotlin): Sie holt das Bild ab, zeigt es im Vollbild und schaltet das
  Display nachts aus.

Hardware ist ein LCD-Bilderrahmen von BWJBSW, Modell **CF106F**:
- 10,1" LCD mit 1280×800 Pixeln, Touch, Netzteil;
- Rockchip RK3126 (32 Bit), 1 GB RAM, Android 6.0.1;
- ab Werk gerootet und mit Hersteller-Apps, die nach Hause telefonieren (siehe [Einrichtung des Rahmens](#einrichtung-des-rahmens)).

Eine Hersteller-Cloud braucht es nicht.

```
Synology Photos (Album je Rahmen)
        │  Photos-API, Nur-Lese-Benutzer
        ▼
bilderrahmen (Container)  :8080 /frame/<id>/image.jpg            ─► cloudflared ─► Internet
                          :8081 /status, /preview/<id>.jpg, /healthz   (nur LAN)
        ▲
        │ stündlich HTTPS + Basic Auth (304, solange sich nichts ändert)
App auf dem CF106F im WLAN der Großeltern (android/)
```

## Was der Dienst macht
- **Auswahl:**
  - Pro Rahmen gibt es eine Shuffle-Bag: Jedes Foto kommt einmal, bevor sich eines wiederholt.
  - Neue Fotos im Album kommen in der nächsten Runde dran, gelöschte fallen heraus.
  - Innerhalb eines Tages bleibt das Bild gleich; das neue kommt ab der Uhrzeit `wake` (Standard 06:00).
- **Aufbereitung:**
  - EXIF-Drehung;
  - Zuschnitt auf 1280×800. Fotos in der anderen Ausrichtung werden ganz gezeigt, vor einem unscharfen, abgedunkelten
    Hintergrund aus demselben Foto;
  - HEIC-Fotos vom iPhone gehen auch.
- **Ausgabe:** `image.jpg` in 1280×800, immer im nativen Querformat. Hängt der Rahmen hochkant
  (`orientation: portrait` oder `portrait-flipped`), ist das Bild schon gedreht; die App zeigt es unverändert.
- **Header an die App:**
  - `X-Refresh-Seconds`: Sekunden bis zum nächsten Tagesbild. Die App fragt dann wieder, sonst stündlich.
  - `X-Display-On`, `X-Display-Off`: wann das Display an ist (Standard 07:00–22:00). Kommen bei jeder Antwort mit,
    auch bei 304 und 503. So lässt sich der Zeitplan in `devices.yaml` ändern, ohne den Rahmen anzufassen.
- **ETag:** Fragt die App am selben Tag noch einmal, antwortet der Dienst mit 304.
- **Status:** WLAN-Signal, App-Version, Laufzeit seit dem Einschalten und letzter Abruf (aus den `X-Frame-*`-Headern)
  stehen unter `/status` und als JSON-Log (`event: frame_request`) auf stdout. Weil die App stündlich fragt, sieht man
  dort auch, ob der Rahmen noch lebt.

## Was die App macht
- Sie ist der **einzige Home-Screen** des Rahmens. Nach jedem Einschalten oder Stromausfall startet sie von selbst;
  die Home-Taste führt zu ihr zurück, die Zurück-Taste tut nichts.
- Sie zeigt das zuletzt geladene Bild im Vollbild, ohne Status- und Navigationsleiste. Ein neues Bild wird
  eingeblendet. Ohne Netz bleibt das alte Bild stehen.
- **Abruf:** stündlich, außerdem zum Bildwechsel laut `X-Refresh-Seconds`, nach dem Einschalten und wenn die Uhrzeit
  gestellt wird (NTP nach dem Booten). Bei Fehlern nach 1, 5, 15 und 30 Minuten, danach stündlich.
- **Display:** In der An-Zeit hält die App das Display an. Danach geht es mit der System-Zeitsperre (60 s) aus. Wer
  nachts auf den Rahmen tippt oder die Ein-Taste drückt, sieht das Bild kurz. Morgens schaltet die App das Display ein.
- **Hinweise auf dem Bild:** Solange noch kein Bild da ist, steht in der Mitte, woran es hängt. Hatte der Rahmen
  2 Tage keine Verbindung, steht klein unten rechts „Seit n Tagen keine Verbindung“.
- **Notausgang:** 10 Sekunden auf das Bild drücken öffnet die WLAN-Einstellungen, z. B. nach einem neuen WLAN-Passwort.
  Die Home-Taste führt zurück zum Bild.
- **TLS:** Android 6 kennt die Roots von Let's Encrypt und Google Trust Services nicht, mit denen Cloudflare
  Zertifikate ausstellt. Die App bringt sie mit ([extra_roots.pem](android/app/src/main/res/raw/extra_roots.pem),
  aus dem Mozilla-Bundle: ISRG Root X1/X2, GTS Root R1/R4, SSL.com TLS RSA/ECC 2022) und vertraut ihnen zusätzlich zum
  System. Die Hostnamenprüfung bleibt unverändert.
- Keine AndroidX- oder Fremdbibliotheken; die APK hat unter 1 MB.

## Konfiguration des Dienstes
`/config/devices.yaml`, Vorlage: [devices.example.yaml](devices.example.yaml).

| Variable | Bedeutung |
|---|---|
| `SYNO_URL` | z. B. `https://<nas>:5001` |
| `SYNO_USER`, `SYNO_PASSWORD` | eigener DSM-Benutzer nur für Synology Photos, ohne 2FA |
| `SYNO_VERIFY_TLS` | `false`, wenn das NAS ein selbstsigniertes Zertifikat hat (Standard `true`) |
| `FRAME_PASSWORD_<ID>` | Basic-Auth-Passwort je Rahmen, mindestens 16 Zeichen (`openssl rand -hex 24`); Benutzername = Geräte-ID |
| `FRAME_PORT`, `STATUS_PORT` | Standard 8080 / 8081 |

Der Zustand (Shuffle-Bag, Status) liegt in `/data/state.json`, das fertige Tagesbild in `/data/cache/`.

## Einrichtung
1. **DSM:** Benutzer `bilderrahmen` anlegen. Er darf nur Synology Photos nutzen und bekommt kein 2FA.
2. **Synology Photos:** Pro Rahmen ein Album anlegen und mit `bilderrahmen` teilen (nur ansehen). Bilder fügst du einfach
   am Handy zum Album hinzu.
3. **Spike:** Zugriff prüfen, bevor der Rahmen dran ist:
   ```sh
   pip install -e .
   SYNO_URL=https://nas:5001 SYNO_USER=bilderrahmen SYNO_PASSWORD=… python -m bilderrahmen.spike "Rahmen Oma+Opa"
   ```
   Der Spike legt `spike_original.bin` und `spike_frame.jpg` im aktuellen Ordner ab; beide sind in `.gitignore`.
4. **NAS:** Stack `nas/bilderrahmen/` aus `agent-home-repo` in Arcane anlegen, siehe dort.
5. **Cloudflare-Tunnel:** Public Hostname `rahmen.<domain>` → `http://<nas>:<Rahmen-Port>`. **Nur** auf den Rahmen-Port
   zeigen lassen, nie auf den Status-Port.
6. **Rahmen:** siehe nächster Abschnitt.

## Einrichtung des Rahmens
Am PC: [Android Platform-Tools](https://developer.android.com/tools/releases/platform-tools)
(`winget install Google.PlatformTools`) und Docker. Am Rahmen: Einstellungen → Über das Tablet → 7× auf
„Build-Nummer“ tippen, dann Entwickleroptionen → USB-Debugging an. Rahmen per USB anschließen und den Dialog
„USB-Debugging zulassen?“ bestätigen.

1. **App bauen:** `android/build.sh` (läuft im Container `ghcr.io/cirruslabs/android-sdk:35`, mit Tests und Lint).
   Das Docker-Volume `bilderrahmen-android` hält den Signaturschlüssel. Updates per `adb install -r` gehen nur mit
   demselben Schlüssel; von einem anderen Rechner aus vorher `adb uninstall de.tomat3.bilderrahmen` und neu einrichten.
2. **App installieren und einrichten:**
   ```sh
   android/provision.sh https://rahmen.<domain> oma-opa   # fragt das Passwort (FRAME_PASSWORD_OMA_OPA) ab
   ```
   Das Skript installiert die App, setzt die Bildschirm-Zeitsperre auf 60 s und übergibt die Zugangsdaten per
   `am broadcast`. Das geht nur über ADB: Der Empfänger verlangt die Berechtigung `DUMP`, die nur die Shell hat.
3. **WLAN** der Großeltern am Rahmen eintragen (Einstellungen oder 10 s auf das Bild drücken).
4. **Erst jetzt** die Hersteller-Apps abschalten. Die Reihenfolge ist wichtig: Die Cloud-Rahmen-App ist ab Werk der
   einzige Home-Screen. Ist sie aus, bevor unsere App installiert ist, hängt der Rahmen beim Booten in der
   Startanimation (Rettung: `adb shell am start -n com.android.launcher3/.Launcher`).
   ```sh
   adb shell 'for p in com.cloudhearing.byjoywe.neutral.frame.android com.dtinfo.tools com.qiuguo.newlicensecode com.adups.fota; do su -c "pm disable $p"; done'
   # Adups ist eine persistente System-App und startet trotz "disabled" neu; deshalb die APK beiseitelegen:
   adb pull /system/app/FotaUpdate/FotaUpdate.apk     # Sicherung
   adb shell 'su -c "mount -o remount,rw /system && mv /system/app/FotaUpdate/FotaUpdate.apk /system/app/FotaUpdate/FotaUpdate.apk.bak && mount -o remount,ro /system"'
   adb shell su -c 'setprop persist.sys.timezone Europe/Berlin'   # ab Werk Europe/Amsterdam
   adb reboot
   ```
   Nach dem Neustart muss die App direkt erscheinen. Prüfen: `adb shell ps | grep -E "adups|cloudhearing|qiuguo|dtinfo"`
   gibt nichts aus.
5. **USB-Debugging (optional) ausschalten**, bevor der Rahmen zu den Großeltern geht. Bleibt es an, kann man den Rahmen
   später per Kabel warten (App-Update, Log, Bootanimation). ADB lauscht nur per USB, nicht im WLAN; wer es nutzen will,
   braucht den Rahmen in der Hand.

Log der App: `adb logcat -s bilderrahmen`. Steht das Bild auf dem Kopf, den Rahmen um 180° drehen. Hängt er hochkant,
in `devices.yaml` `orientation: portrait` setzen (steht es dann auf dem Kopf: `portrait-flipped`) und den Container
neu starten; der Rahmen bekommt das gedrehte Bild beim nächsten Abruf (spätestens nach einer Stunde, sofort nach Neustart des Rahmens).

### Startlogo bei hochkant stehendem Rahmen
Das Logo beim Booten ist die Android-Bootanimation (`/system/media/bootanimation.zip`, gemacht fürs Querformat).
`android/bootanimation.py` dreht sie in dieselbe Richtung wie `orientation` in `devices.yaml`:
```sh
adb pull /system/media/bootanimation.zip original.zip
python android/bootanimation.py original.zip bootanimation.zip portrait-flipped
adb push bootanimation.zip /data/local/tmp/
adb shell 'su -c "mount -o remount,rw /system && cp -p /system/media/bootanimation.zip /system/media/bootanimation.zip.bak && cp /data/local/tmp/bootanimation.zip /system/media/ && chmod 644 /system/media/bootanimation.zip && mount -o remount,ro /system"'
```
Zurück zum Original: `bootanimation.zip.bak` wieder nach `bootanimation.zip` kopieren.

## Sicherheit
- Der Rahmen-Port verlangt Basic Auth pro Gerät; die Prüfung läuft in konstanter Zeit. `/status` und `/preview` antworten
  nur auf dem Status-Port.
- Die App prüft das HTTPS-Zertifikat gegen den System-Store und die mitgelieferten Roots; `http://` lehnt sie ab. Das
  Rahmen-Passwort liegt in den privaten Einstellungen der App und öffnet nur das Tagesbild dieses Rahmens. Geht der
  Rahmen verloren, wechselst du das Passwort.
- Der CF106F ist **ab Werk gerootet** (`/bin/su`, `daemonsu`) und hat den Sicherheitspatch von 2019. Er gehört nur in ein
  WLAN, in dem sonst nichts Wichtiges hängt (Gastnetz), und bekommt keine weiteren Apps.

## Entwicklung
```sh
python -m venv .venv && .venv/Scripts/python -m pip install -e ".[dev]"
.venv/Scripts/python -m pytest -q
android/build.sh                       # App: Unit-Tests, Lint, APK
```
CI testet den Dienst und baut die App; die APK liegt als Artefakt am Lauf.

Release des Dienstes: `git tag v0.1.0 && git push --tags` startet CI. Die baut und pusht
`ghcr.io/tomat3/bilderrahmen:0.1.0` (amd64 und arm64).
