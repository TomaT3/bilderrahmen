package de.tomat3.bilderrahmen

import android.content.Context
import java.io.File

/** Zustand der App in privaten SharedPreferences; das aktuelle Bild liegt als Datei im App-Verzeichnis. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("rahmen", Context.MODE_PRIVATE)
    val imageFile = File(context.filesDir, "current.jpg")

    var config: FrameConfig?
        get() {
            val url = prefs.getString("url", null) ?: return null
            val id = prefs.getString("id", null) ?: return null
            val pw = prefs.getString("password", null) ?: return null
            return runCatching { FrameConfig.create(url, id, pw) }.getOrNull()
        }
        set(value) {
            prefs.edit()
                .putString("url", value?.baseUrl)
                .putString("id", value?.deviceId)
                .putString("password", value?.password)
                // anderer Server/Rahmen: Bild neu holen und mit sauberem Fehlerzähler anfangen
                .remove("etag")
                .remove("failures")
                .remove("last_error")
                .commit()
        }

    var etag: String?
        get() = prefs.getString("etag", null)?.takeIf { imageFile.exists() }
        set(value) { prefs.edit().putString("etag", value).commit() }

    var displayOn: ClockTime
        get() = ClockTime.parse(prefs.getString("display_on", null)) ?: Schedule.DEFAULT_ON
        set(value) { prefs.edit().putString("display_on", value.toString()).commit() }

    var displayOff: ClockTime
        get() = ClockTime.parse(prefs.getString("display_off", null)) ?: Schedule.DEFAULT_OFF
        set(value) { prefs.edit().putString("display_off", value.toString()).commit() }

    var failures: Int
        get() = prefs.getInt("failures", 0)
        set(value) { prefs.edit().putInt("failures", value).commit() }

    /** Kurzer Fehlertext für die Anzeige, solange noch kein Bild da ist. */
    var lastError: String?
        get() = prefs.getString("last_error", null)
        set(value) { prefs.edit().putString("last_error", value).commit() }

    var lastSuccessMillis: Long
        get() = prefs.getLong("last_success", 0)
        set(value) { prefs.edit().putLong("last_success", value).commit() }
}
