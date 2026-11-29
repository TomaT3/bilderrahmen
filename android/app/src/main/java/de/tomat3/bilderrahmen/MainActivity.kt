package de.tomat3.bilderrahmen

import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast

/** Vollbild mit dem Tagesbild; zugleich der Home-Screen des Rahmens. */
class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var image: ImageView
    private lateinit var message: TextView
    private lateinit var hint: TextView
    private var shownModified = -1L
    private val handler = Handler(Looper.getMainLooper())
    private val openWifiSettings = Runnable {
        Toast.makeText(this, "WLAN-Einstellungen", Toast.LENGTH_SHORT).show()
        startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    private val updates = { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
        )
        image = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        message = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            gravity = Gravity.CENTER
            setPadding(64, 64, 64, 64)
        }
        hint = TextView(this).apply {
            setTextColor(Color.argb(200, 255, 255, 255))
            setShadowLayer(4f, 0f, 0f, Color.BLACK)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(24, 16, 24, 16)
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(image, FrameLayout.LayoutParams(-1, -1))
            addView(message, FrameLayout.LayoutParams(-1, -1))
            addView(hint, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END))
        })
    }

    override fun onResume() {
        super.onResume()
        Alarms.updateListener = updates
        hideSystemUi()
        Alarms.scheduleDisplay(this)
        // Erster Start, nach langer Pause oder ohne Bild: gleich abrufen; danach steuert der Alarm
        val stale = System.currentTimeMillis() - store.lastSuccessMillis > (FetchPolicy.MAX_DELAY_S + 300) * 1000
        if (stale || !store.imageFile.exists()) AlarmReceiver.startFetch(this)
        refresh()
    }

    override fun onPause() {
        if (Alarms.updateListener === updates) Alarms.updateListener = null
        handler.removeCallbacks(openWifiSettings)
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    /** Zurück-Taste tut nichts: Der Rahmen ist der Home-Screen. */
    @Deprecated("Android 6 kennt nur onBackPressed")
    override fun onBackPressed() = Unit

    /** 10 Sekunden gedrückt halten öffnet die WLAN-Einstellungen (z. B. neues WLAN-Passwort). */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> handler.postDelayed(openWifiSettings, 10_000)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN ->
                handler.removeCallbacks(openWifiSettings)
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun refresh() {
        applyDisplaySchedule()
        showImage()
        val file = store.imageFile
        message.text = when {
            file.exists() -> ""
            store.config == null -> "Bilderrahmen ist noch nicht eingerichtet."
            else -> "Noch kein Foto da.\n\n" + (store.lastError ?: "Wird geladen …")
        }
        message.visibility = if (file.exists()) View.GONE else View.VISIBLE
        val days = (System.currentTimeMillis() - store.lastSuccessMillis) / 86_400_000L
        val offline = file.exists() && store.lastSuccessMillis > 0 && days >= 2
        hint.text = if (offline) "Seit $days Tagen keine Verbindung" else ""
        hint.visibility = if (offline) View.VISIBLE else View.GONE
    }

    private fun showImage() {
        val file = store.imageFile
        val modified = if (file.exists()) file.lastModified() else 0L
        if (modified == shownModified) return
        shownModified = modified
        val bitmap = if (file.exists()) BitmapFactory.decodeFile(file.path) else null
        image.setImageBitmap(bitmap)
        if (bitmap != null) {
            image.alpha = 0f
            image.animate().alpha(1f).setDuration(1500).start()
        }
    }

    /** In der An-Zeit bleibt das Display an; sonst geht es nach der System-Zeitsperre aus (bei Berührung wieder kurz an). */
    private fun applyDisplaySchedule() {
        val now = Schedule.clockTimeAt(System.currentTimeMillis())
        if (Schedule.isDisplayOn(now, store.displayOn, store.displayOff)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    @Suppress("DEPRECATION")
    private fun hideSystemUi() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }
}
