package de.tomat3.bilderrahmen

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Einrichtung per ADB (nur die Shell darf das, siehe android:permission im Manifest):
 *   adb shell am broadcast -a de.tomat3.bilderrahmen.CONFIGURE -n de.tomat3.bilderrahmen/.ConfigReceiver \
 *     --es url https://… --es id oma-opa --es password …
 * Das Ergebnis steht im Rückgabewert (result=1 ok, 0 Fehler) und in den Daten der Antwort.
 */
class ConfigReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        try {
            val config = FrameConfig.create(
                intent.getStringExtra("url"),
                intent.getStringExtra("id"),
                intent.getStringExtra("password"),
            )
            Store(context).config = config
            Log.i(TAG, "Konfiguration gesetzt: $config")
            setResult(1, "ok: ${config.imageUrl}", null)
            AlarmReceiver.startFetch(context)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Konfiguration abgelehnt: ${e.message}")
            setResult(0, "Fehler: ${e.message}", null)
        }
    }

    private companion object {
        const val TAG = "bilderrahmen"
    }
}
