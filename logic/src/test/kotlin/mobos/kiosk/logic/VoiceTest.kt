package mobos.kiosk.logic

import mobos.kiosk.logic.voice.Announcement
import mobos.kiosk.logic.voice.IndianNumbers
import mobos.kiosk.logic.voice.PhraseBooks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTest {
    @Test fun hindiPayment() {
        val u = PhraseBooks.get("hi").build(Announcement.PaymentReceived(500.0))
        assertEquals("500 रुपये प्राप्त हुए", u.text)
        assertEquals(listOf("chime", "n_5", "hundred", "rupees", "received"), u.clipKeys())
    }

    @Test fun englishPaise() {
        val u = PhraseBooks.get("en").build(Announcement.PaymentReceived(20.5))
        assertEquals("Received 20 rupees and 50 paise", u.text)
        assertEquals(listOf("chime", "received", "n_20", "rupees", "and", "n_50", "paise"), u.clipKeys())
    }

    @Test fun token() {
        assertEquals("टोकन नंबर 12, काउंटर 2", PhraseBooks.get("hi").build(Announcement.Token(12, "2")).text)
        assertNull(PhraseBooks.get("en").build(Announcement.Token(3, "B")).clipKeys()) // "B" has no clip
    }

    @Test fun unknownLanguageFallsBackToEnglish() = assertEquals("en", PhraseBooks.get("ta").code)

    @Test fun numbers() {
        assertEquals(listOf("n_0"), IndianNumbers.clipKeys(0))
        assertEquals(listOf("n_7"), IndianNumbers.clipKeys(7))
        assertEquals(listOf("n_1", "thousand", "n_2", "hundred", "n_50"), IndianNumbers.clipKeys(1250))
        assertEquals(listOf("n_1", "lakh", "n_25", "thousand"), IndianNumbers.clipKeys(125000))
        assertEquals(listOf("n_2", "crore", "n_5", "lakh"), IndianNumbers.clipKeys(20500000))
        val all = IndianNumbers.allClipKeys().toSet()
        for (n in listOf(1L, 99L, 101L, 4999L, 99999L, 500000L)) assertTrue(all.containsAll(IndianNumbers.clipKeys(n)))
    }
}
