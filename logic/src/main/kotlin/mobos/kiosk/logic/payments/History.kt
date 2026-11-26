package mobos.kiosk.logic.payments

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** One day in the payment history screen. */
data class DaySection(
    /** "2026-11-26", stable key. */
    val dateKey: String,
    /** "Today", "Yesterday", "Tue, 24 Nov 2026" (or Hindi). */
    val label: String,
    val total: Double,
    val count: Int,
    /** Newest first. Test payments are listed but not counted in [total]/[count]. */
    val items: List<PaymentRecord>,
)

/**
 * Groups saved payments by calendar day for the history screen (newest day first),
 * and formats amounts and times the Indian way.
 */
object History {

    private val EN_DAYS = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    private val HI_DAYS = arrayOf("रवि", "सोम", "मंगल", "बुध", "गुरु", "शुक्र", "शनि")
    private val EN_MONTHS = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val HI_MONTHS = arrayOf("जन", "फ़र", "मार्च", "अप्रै", "मई", "जून", "जुला", "अग", "सितं", "अक्टू", "नवं", "दिसं")

    fun group(
        records: List<PaymentRecord>,
        nowMillis: Long,
        language: String = "en",
        zone: TimeZone = TimeZone.getDefault(),
    ): List<DaySection> {
        val todayKey = dayKey(nowMillis, zone)
        val yesterdayKey = dayKey(nowMillis - 86_400_000L, zone)
        return records
            .sortedByDescending { it.timeMillis }
            .groupBy { dayKey(it.timeMillis, zone) }
            .map { (key, items) ->
                val real = items.filter { !it.test }
                DaySection(
                    dateKey = key,
                    label = when (key) {
                        todayKey -> if (language == "hi") "आज" else "Today"
                        yesterdayKey -> if (language == "hi") "कल" else "Yesterday"
                        else -> dateLabel(items.first().timeMillis, language, zone)
                    },
                    total = real.sumOf { it.amount },
                    count = real.size,
                    items = items,
                )
            }
            .sortedByDescending { it.dateKey }
    }

    fun dayKey(millis: Long, zone: TimeZone = TimeZone.getDefault()): String {
        val c = Calendar.getInstance(zone).apply { timeInMillis = millis }
        return String.format(
            Locale.US, "%04d-%02d-%02d",
            c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun dateLabel(millis: Long, language: String, zone: TimeZone = TimeZone.getDefault()): String {
        val c = Calendar.getInstance(zone).apply { timeInMillis = millis }
        val dow = c.get(Calendar.DAY_OF_WEEK) - 1
        val month = c.get(Calendar.MONTH)
        val day = c.get(Calendar.DAY_OF_MONTH)
        val year = c.get(Calendar.YEAR)
        return if (language == "hi") "${HI_DAYS[dow]}, $day ${HI_MONTHS[month]} $year"
        else "${EN_DAYS[dow]}, $day ${EN_MONTHS[month]} $year"
    }

    /** "10:05 AM" (12-hour clock, as shops read it). */
    fun timeLabel(millis: Long, zone: TimeZone = TimeZone.getDefault()): String {
        val c = Calendar.getInstance(zone).apply { timeInMillis = millis }
        var h = c.get(Calendar.HOUR)
        if (h == 0) h = 12
        val ampm = if (c.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM"
        return String.format(Locale.US, "%d:%02d %s", h, c.get(Calendar.MINUTE), ampm)
    }

    /** Indian digit grouping: 1250 -> "1,250", 125000 -> "1,25,000", 99.5 -> "99.50". */
    fun formatInr(amount: Double): String {
        val negative = amount < 0
        val paiseTotal = Math.round(Math.abs(amount) * 100)
        val rupees = paiseTotal / 100
        val paise = paiseTotal % 100
        val digits = rupees.toString()
        val grouped = if (digits.length <= 3) digits else {
            val last3 = digits.takeLast(3)
            val rest = digits.dropLast(3)
            val parts = ArrayList<String>()
            var r = rest
            while (r.length > 2) { parts.add(0, r.takeLast(2)); r = r.dropLast(2) }
            if (r.isNotEmpty()) parts.add(0, r)
            parts.joinToString(",") + "," + last3
        }
        val body = if (paise == 0L) grouped else grouped + "." + String.format(Locale.US, "%02d", paise)
        return (if (negative) "-" else "") + body
    }
}
