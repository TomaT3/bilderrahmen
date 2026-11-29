package de.tomat3.bilderrahmen

import android.app.IntentService
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.wifi.WifiManager
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocketFactory

/** Holt das Tagesbild vom NAS-Dienst. IntentService: Abrufe laufen nacheinander in einem Hintergrund-Thread. */
@Suppress("DEPRECATION")
class FetchService : IntentService("fetch") {

    override fun onHandleIntent(intent: Intent?) {
        try {
            val store = Store(this)
            val config = store.config
            if (config == null) {
                store.lastError = "Nicht eingerichtet (siehe README, Abschnitt Einrichtung)"
                Alarms.notifyActivity(this)
                return
            }
            val delay = try {
                fetch(store, config)
            } catch (e: Exception) {
                fail(store, e.javaClass.simpleName + ": " + (e.message ?: ""))
            }
            Alarms.scheduleFetch(this, delay)
            Alarms.scheduleDisplay(this)
            Alarms.notifyActivity(this)
        } finally {
            FetchWakeLock.release()
        }
    }

    /** Ein Abruf; liefert die Sekunden bis zum nächsten. */
    private fun fetch(store: Store, config: FrameConfig): Long {
        val conn = URL(config.imageUrl).openConnection() as HttpURLConnection
        try {
            if (conn is HttpsURLConnection) conn.sslSocketFactory = socketFactory()
            conn.connectTimeout = 20_000
            conn.readTimeout = 60_000
            conn.useCaches = false
            val credentials = "${config.deviceId}:${config.password}".toByteArray(Charsets.UTF_8)
            conn.setRequestProperty("Authorization", "Basic " + Base64.encodeToString(credentials, Base64.NO_WRAP))
            store.etag?.let { conn.setRequestProperty("If-None-Match", it) }
            conn.setRequestProperty("X-Frame-App-Version", BuildConfigInfo.versionName(this))
            conn.setRequestProperty("X-Frame-Uptime-Seconds", (SystemClock.elapsedRealtime() / 1000).toString())
            wifiRssi()?.let { conn.setRequestProperty("X-Frame-WiFi-RSSI", it.toString()) }

            val code = conn.responseCode
            // Den Display-Zeitplan schickt der Server immer mit, auch bei 304 und 503
            ClockTime.parse(conn.getHeaderField("X-Display-On"))?.let { store.displayOn = it }
            ClockTime.parse(conn.getHeaderField("X-Display-Off"))?.let { store.displayOff = it }
            val refresh = conn.getHeaderField("X-Refresh-Seconds")?.toLongOrNull()

            when (code) {
                HttpURLConnection.HTTP_OK -> saveImage(store, conn, conn.getHeaderField("ETag"))
                HttpURLConnection.HTTP_NOT_MODIFIED -> Unit
                HttpURLConnection.HTTP_UNAUTHORIZED -> return fail(store, "Zugang abgelehnt (401): Geräte-ID oder Passwort falsch")
                else -> return fail(store, "Server antwortet $code")
            }
            store.failures = 0
            store.lastError = null
            store.lastSuccessMillis = System.currentTimeMillis()
            Log.i(TAG, "Abruf ok ($code), nächster in ${FetchPolicy.afterSuccess(refresh)} s")
            return FetchPolicy.afterSuccess(refresh)
        } finally {
            conn.disconnect()
        }
    }

    private fun saveImage(store: Store, conn: HttpURLConnection, etag: String?) {
        val tmp = File(filesDir, "download.tmp")
        conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
        // Nur ein vollständig lesbares Bild ersetzt das alte
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(tmp.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            tmp.delete()
            throw IOException("Antwort ist kein Bild")
        }
        if (!tmp.renameTo(store.imageFile)) {
            tmp.delete()
            throw IOException("Bild konnte nicht gespeichert werden")
        }
        store.etag = etag
    }

    private fun fail(store: Store, message: String): Long {
        store.failures = store.failures + 1
        store.lastError = message
        Log.w(TAG, "Abruf fehlgeschlagen (${store.failures}×): $message")
        return FetchPolicy.afterFailure(store.failures)
    }

    private fun wifiRssi(): Int? = runCatching {
        val wifi = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
        wifi.connectionInfo?.rssi?.takeIf { it > -127 && it < 0 }
    }.getOrNull()

    private fun socketFactory(): SSLSocketFactory =
        cachedFactory ?: Tls.socketFactory(resources.openRawResource(R.raw.extra_roots)).also { cachedFactory = it }

    private companion object {
        const val TAG = "bilderrahmen"
        @Volatile var cachedFactory: SSLSocketFactory? = null
    }
}

object BuildConfigInfo {
    fun versionName(context: android.content.Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
}
