package de.tomat3.bilderrahmen

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Alarms.ACTION_DISPLAY -> {
                Alarms.scheduleDisplay(context)
                val store = Store(context)
                val now = Schedule.clockTimeAt(System.currentTimeMillis())
                if (Schedule.isDisplayOn(now, store.displayOn, store.displayOff)) wakeScreen(context)
                Alarms.notifyActivity(context)
            }
            // Alarm für den Abruf, Neustart, Uhrzeit gestellt (NTP nach dem Einschalten), App aktualisiert
            else -> {
                Alarms.scheduleDisplay(context)
                Alarms.notifyActivity(context)
                startFetch(context)
            }
        }
    }

    companion object {
        fun startFetch(context: Context) {
            FetchWakeLock.acquire(context)
            context.startService(Intent(context, FetchService::class.java))
        }

        /** Schaltet das Display morgens ein und holt den Rahmen nach vorn (über einen evtl. Sperrbildschirm). */
        private fun wakeScreen(context: Context) {
            val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            @Suppress("DEPRECATION")
            power.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "bilderrahmen:display",
            ).acquire(10_000L)
            context.startActivity(
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
