package de.tomat3.bilderrahmen

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.PowerManager

/** Weckzeiten über den AlarmManager: nächster Abruf und nächster Wechsel des Displays. */
object Alarms {
    const val ACTION_FETCH = "de.tomat3.bilderrahmen.FETCH"
    const val ACTION_DISPLAY = "de.tomat3.bilderrahmen.DISPLAY"

    /** Die sichtbare MainActivity; nur im selben Prozess, deshalb kein Broadcast, den andere Apps senden könnten. */
    @Volatile var updateListener: (() -> Unit)? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun scheduleFetch(context: Context, delaySeconds: Long) {
        set(context, ACTION_FETCH, System.currentTimeMillis() + delaySeconds * 1000)
    }

    fun scheduleDisplay(context: Context) {
        val store = Store(context)
        val next = Schedule.nextDisplayChange(System.currentTimeMillis(), store.displayOn, store.displayOff)
        if (next == null) cancel(context, ACTION_DISPLAY) else set(context, ACTION_DISPLAY, next)
    }

    /** Neues Bild oder Display-Zeitplan geändert: die sichtbare MainActivity neu zeichnen lassen. */
    @Suppress("UNUSED_PARAMETER")
    fun notifyActivity(context: Context) {
        mainHandler.post { updateListener?.invoke() }
    }

    private fun pending(context: Context, action: String): PendingIntent =
        PendingIntent.getBroadcast(
            context, action.hashCode(),
            Intent(context, AlarmReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun set(context: Context, action: String, atMillis: Long) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending(context, action))
    }

    private fun cancel(context: Context, action: String) {
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending(context, action))
    }
}

/** Hält die CPU wach, bis der FetchService fertig ist (Muster des alten WakefulBroadcastReceiver). */
object FetchWakeLock {
    private var lock: PowerManager.WakeLock? = null

    @Synchronized
    fun acquire(context: Context) {
        val current = lock ?: (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bilderrahmen:fetch")
            .apply { setReferenceCounted(false) }
            .also { lock = it }
        current.acquire(3 * 60 * 1000L)
    }

    @Synchronized
    fun release() {
        lock?.takeIf { it.isHeld }?.release()
    }
}
