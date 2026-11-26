package mobos.kiosk.logic.device

/**
 * Old phones sit on the charger 24/7. Heat and constant 100% charge swell batteries, and a
 * swollen battery is a fire risk. This decides when to warn.
 *
 * Inputs come from Android's ACTION_BATTERY_CHANGED (temperature is in tenths of a degree).
 * Health codes are BatteryManager.BATTERY_HEALTH_* values.
 */
object Battery {
    enum class Level { OK, WARN, CRITICAL }

    data class Status(val level: Level, val reasons: List<String>)

    const val HEALTH_GOOD = 2
    const val HEALTH_OVERHEAT = 3
    const val HEALTH_DEAD = 4
    const val HEALTH_OVER_VOLTAGE = 5
    const val HEALTH_FAILURE = 6
    const val HEALTH_COLD = 7

    const val WARN_C = 45.0
    const val CRITICAL_C = 50.0
    /** Plugged in at 100% for this long -> suggest a timer plug. */
    const val FULL_TOO_LONG_HOURS = 72

    fun evaluate(tempTenthsC: Int, health: Int, levelPercent: Int, plugged: Boolean, hoursPluggedAtFull: Int): Status {
        val t = tempTenthsC / 10.0
        val reasons = ArrayList<String>()
        var level = Level.OK
        fun raise(l: Level, why: String) { reasons.add(why); if (l.ordinal > level.ordinal) level = l }

        if (t >= CRITICAL_C) raise(Level.CRITICAL, "Battery very hot (${t}°C). Unplug and move to shade.")
        else if (t >= WARN_C) raise(Level.WARN, "Battery hot (${t}°C). Keep the phone out of the sun and away from other heat.")
        when (health) {
            HEALTH_OVERHEAT -> raise(Level.CRITICAL, "Android reports the battery is overheating.")
            HEALTH_DEAD, HEALTH_FAILURE -> raise(Level.CRITICAL, "Battery failed. Check it for swelling and replace it.")
            HEALTH_OVER_VOLTAGE -> raise(Level.CRITICAL, "Charger over-voltage. Use a different charger.")
        }
        if (plugged && levelPercent >= 100 && hoursPluggedAtFull >= FULL_TOO_LONG_HOURS)
            raise(Level.WARN, "On charge at 100% for ${hoursPluggedAtFull}h. A timer plug (e.g. 2h on / 4h off) helps the battery last.")
        if (!plugged && levelPercent <= 15)
            raise(Level.WARN, "Battery low ($levelPercent%) and not charging.")
        return Status(level, reasons)
    }
}
