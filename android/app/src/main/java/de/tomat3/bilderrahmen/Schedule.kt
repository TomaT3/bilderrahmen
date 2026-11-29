package de.tomat3.bilderrahmen

import java.util.Calendar
import java.util.TimeZone

/** Uhrzeit ohne Datum, in Minuten seit Mitternacht (java.time gibt es auf Android 6 noch nicht). */
data class ClockTime(val hour: Int, val minute: Int) {
    init {
        require(hour in 0..23 && minute in 0..59) { "Ungültige Uhrzeit $hour:$minute" }
    }

    val minuteOfDay: Int get() = hour * 60 + minute

    override fun toString(): String = "%02d:%02d".format(hour, minute)

    companion object {
        private val PATTERN = Regex("""^([01]?\d|2[0-3]):([0-5]\d)$""")

        /** "07:30" -> 07:30; alles andere -> null. */
        fun parse(text: String?): ClockTime? {
            val match = PATTERN.matchEntire(text?.trim() ?: return null) ?: return null
            return ClockTime(match.groupValues[1].toInt(), match.groupValues[2].toInt())
        }
    }
}

object Schedule {
    val DEFAULT_ON = ClockTime(7, 0)
    val DEFAULT_OFF = ClockTime(22, 0)

    /** Ob das Display zur Uhrzeit [now] an sein soll. Gleiche Zeiten = immer an; on > off = über Mitternacht. */
    fun isDisplayOn(now: ClockTime, on: ClockTime, off: ClockTime): Boolean {
        val n = now.minuteOfDay
        return when {
            on == off -> true
            on.minuteOfDay < off.minuteOfDay -> n >= on.minuteOfDay && n < off.minuteOfDay
            else -> n >= on.minuteOfDay || n < off.minuteOfDay
        }
    }

    /** Nächster Zeitpunkt (epoch ms) nach [nowMillis], an dem die Ortszeit [time] ist. Sommer-/Winterzeit über Calendar. */
    fun nextOccurrence(nowMillis: Long, time: ClockTime, zone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(zone)
        cal.timeInMillis = nowMillis
        cal.set(Calendar.HOUR_OF_DAY, time.hour)
        cal.set(Calendar.MINUTE, time.minute)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= nowMillis) cal.add(Calendar.DAY_OF_MONTH, 1)
        return cal.timeInMillis
    }

    /** Nächster Wechsel an/aus nach [nowMillis]; null, wenn das Display immer an ist. */
    fun nextDisplayChange(nowMillis: Long, on: ClockTime, off: ClockTime, zone: TimeZone = TimeZone.getDefault()): Long? {
        if (on == off) return null
        return minOf(nextOccurrence(nowMillis, on, zone), nextOccurrence(nowMillis, off, zone))
    }

    fun clockTimeAt(millis: Long, zone: TimeZone = TimeZone.getDefault()): ClockTime {
        val cal = Calendar.getInstance(zone)
        cal.timeInMillis = millis
        return ClockTime(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
    }
}

/** Wann der nächste Abruf fällig ist. */
object FetchPolicy {
    const val MIN_DELAY_S = 60L
    // Auch wenn das neue Bild erst morgen kommt: stündlich melden, damit /status zeigt, dass der Rahmen lebt
    const val MAX_DELAY_S = 3600L
    private val RETRY_S = longArrayOf(60, 5 * 60, 15 * 60, 30 * 60)

    /** Nach erfolgreichem Abruf (200/304): bis zum nächsten Tagesbild laut Server, höchstens eine Stunde. */
    fun afterSuccess(refreshSeconds: Long?): Long =
        (refreshSeconds ?: MAX_DELAY_S).coerceIn(MIN_DELAY_S, MAX_DELAY_S)

    /** Nach dem [failures]-ten Fehlschlag in Folge (ab 1): erst schnell, dann seltener, höchstens stündlich. */
    fun afterFailure(failures: Int): Long =
        if (failures <= 0) MIN_DELAY_S else RETRY_S.getOrElse(failures - 1) { MAX_DELAY_S }
}
