package mobos.kiosk.logic

import mobos.kiosk.logic.payments.History
import mobos.kiosk.logic.payments.PaymentRecord
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class HistoryTest {
    private val ist = TimeZone.getTimeZone("Asia/Kolkata")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        Calendar.getInstance(ist).apply { clear(); set(y, mo - 1, d, h, mi) }.timeInMillis

    @Test fun groupsByDayNewestFirst() {
        val now = at(2026, 11, 26, 18, 0)
        val recs = listOf(
            PaymentRecord(1, at(2026, 11, 26, 10, 5), 250.0, "PhonePe", "Ramesh"),
            PaymentRecord(2, at(2026, 11, 26, 17, 40), 50.0, "Paytm", null),
            PaymentRecord(3, at(2026, 11, 25, 9, 0), 100.0, "GPay", "Asha"),
            PaymentRecord(4, at(2026, 11, 24, 23, 59), 10.0, "GPay", null),
            PaymentRecord(5, at(2026, 11, 26, 11, 0), 999.0, "Test button", null, test = true),
        )
        val g = History.group(recs, now, "en", ist)
        assertEquals(listOf("Today", "Yesterday", "Tue, 24 Nov 2026"), g.map { it.label })
        assertEquals(300.0, g[0].total, 0.001)
        assertEquals(2, g[0].count)            // test payment not counted
        assertEquals(3, g[0].items.size)       // but listed
        assertEquals(2L, g[0].items[0].id)     // newest first
        assertEquals(listOf("आज", "कल"), History.group(recs, now, "hi", ist).take(2).map { it.label })
    }

    @Test fun timeAndMoney() {
        assertEquals("10:05 AM", History.timeLabel(at(2026, 11, 26, 10, 5), ist))
        assertEquals("12:00 PM", History.timeLabel(at(2026, 11, 26, 12, 0), ist))
        assertEquals("12:30 AM", History.timeLabel(at(2026, 11, 26, 0, 30), ist))
        assertEquals("1,250", History.formatInr(1250.0))
        assertEquals("1,25,000", History.formatInr(125000.0))
        assertEquals("1,00,00,000", History.formatInr(1e7))
        assertEquals("99.50", History.formatInr(99.5))
        assertEquals("0", History.formatInr(0.0))
        assertEquals("999", History.formatInr(999.0))
    }
}

class UpiQrTest {
    @org.junit.Test fun roundTrip() {
        val link = mobos.kiosk.logic.payments.UpiQr.build("sharma@okaxis", "Sharma Store")
        assertEquals("upi://pay?pa=sharma%40okaxis&pn=Sharma%20Store&cu=INR", link)
        val info = mobos.kiosk.logic.payments.UpiQr.parse(link)!!
        assertEquals("sharma@okaxis", info.upiId)
        assertEquals("Sharma Store", info.name)
        assertEquals(null, mobos.kiosk.logic.payments.UpiQr.parse("https://evil.com"))
        assertEquals(null, mobos.kiosk.logic.payments.UpiQr.parse("upi://pay?pa=notanid"))
        assertEquals(12.5, mobos.kiosk.logic.payments.UpiQr.parse("upi://pay?pa=a.b@ybl&am=12.50")!!.amount!!, 0.001)
    }
}
