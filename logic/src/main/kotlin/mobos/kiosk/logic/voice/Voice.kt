package mobos.kiosk.logic.voice

/**
 * THE VOICE LAYER (pure logic part).
 *
 * Flow:  something happens  ->  [Announcement]  ->  [PhraseBook] for the chosen language
 *        ->  [Utterance] (a list of [VoiceToken]s + the full sentence)  ->  a voice engine on the
 *        phone plays it (see app/.../voice/).
 *
 * Why tokens? Two kinds of engines must be able to speak the same utterance:
 *  1. Text-to-speech: just reads [Utterance.text].
 *  2. Recorded voice packs (a regional voice, a custom voice, the shop owner's own voice):
 *     play one short audio clip per token. [Utterance.clipKeys] lists exactly which clip files
 *     are needed, e.g. ["chime", "n_5", "hundred", "rupees", "received"].
 *
 * Adding a language = write one PhraseBook and register it in [PhraseBooks]. Nothing else changes.
 */
sealed class Announcement {
    data class PaymentReceived(val amount: Double) : Announcement()
    data class Token(val number: Int, val counter: String? = null) : Announcement()
    /** Free text (only TTS can say this; voice packs fall back to TTS). */
    data class Custom(val text: String) : Announcement()
    object Test : Announcement()
}

sealed class VoiceToken {
    object Chime : VoiceToken()
    /** A whole number, spoken in the Indian system (lakh/crore). */
    data class Number(val value: Long) : VoiceToken()
    /** A fixed phrase clip, e.g. "rupees", "paise", "received", "token_number". */
    data class Clip(val key: String) : VoiceToken()
    /** Text that has no clip (names etc.). Packs can't play it, so the engine uses TTS. */
    data class Text(val text: String) : VoiceToken()
}

data class Utterance(
    /** BCP-47 language code for TTS, e.g. "hi-IN". */
    val locale: String,
    /** The full sentence for TTS. */
    val text: String,
    val tokens: List<VoiceToken>,
) {
    /** Clip file keys a recorded pack needs, in play order. null if some token has no clip. */
    fun clipKeys(): List<String>? {
        val out = ArrayList<String>()
        for (t in tokens) when (t) {
            is VoiceToken.Chime -> out.add("chime")
            is VoiceToken.Clip -> out.add(t.key)
            is VoiceToken.Number -> out.addAll(IndianNumbers.clipKeys(t.value))
            is VoiceToken.Text -> return null
        }
        return out
    }
}

/** Builds what to say, in one language. */
interface PhraseBook {
    /** Short code, e.g. "hi", "en". Also the voice-pack language folder name. */
    val code: String
    /** Name shown in the setup panel, in that language. */
    val displayName: String
    /** TTS locale, e.g. "hi-IN". */
    val locale: String
    fun build(a: Announcement): Utterance
    /** Spoken form of a whole number, for TTS (TTS engines read digits fine, but this keeps lakh/crore right). */
    fun numberText(n: Long): String = n.toString()
}

object PhraseBooks {
    private val books = linkedMapOf<String, PhraseBook>()

    init {
        register(HindiPhrases)
        register(EnglishPhrases)
    }

    fun register(book: PhraseBook) { books[book.code] = book }
    fun get(code: String?): PhraseBook = books[code] ?: EnglishPhrases
    fun all(): List<PhraseBook> = books.values.toList()
}

internal fun splitRupees(amount: Double): Pair<Long, Long> {
    val paiseTotal = Math.round(amount * 100)
    return paiseTotal / 100 to paiseTotal % 100
}

object HindiPhrases : PhraseBook {
    override val code = "hi"
    override val displayName = "हिंदी"
    override val locale = "hi-IN"

    override fun build(a: Announcement): Utterance = when (a) {
        is Announcement.PaymentReceived -> {
            val (r, p) = splitRupees(a.amount)
            if (p > 0) Utterance(locale, "$r रुपये $p पैसे प्राप्त हुए", listOf(
                VoiceToken.Chime, VoiceToken.Number(r), VoiceToken.Clip("rupees"),
                VoiceToken.Number(p), VoiceToken.Clip("paise"), VoiceToken.Clip("received")))
            else Utterance(locale, "$r रुपये प्राप्त हुए", listOf(
                VoiceToken.Chime, VoiceToken.Number(r), VoiceToken.Clip("rupees"), VoiceToken.Clip("received")))
        }
        is Announcement.Token -> {
            val counter = a.counter
            if (counter.isNullOrBlank()) Utterance(locale, "टोकन नंबर ${a.number}", listOf(
                VoiceToken.Chime, VoiceToken.Clip("token_number"), VoiceToken.Number(a.number.toLong())))
            else Utterance(locale, "टोकन नंबर ${a.number}, काउंटर $counter", listOf(
                VoiceToken.Chime, VoiceToken.Clip("token_number"), VoiceToken.Number(a.number.toLong()),
                VoiceToken.Clip("counter"), counterToken(counter)))
        }
        is Announcement.Custom -> Utterance(locale, a.text, listOf(VoiceToken.Text(a.text)))
        Announcement.Test -> Utterance(locale, "आवाज़ ठीक है", listOf(VoiceToken.Chime, VoiceToken.Clip("test")))
    }
}

object EnglishPhrases : PhraseBook {
    override val code = "en"
    override val displayName = "English"
    override val locale = "en-IN"

    override fun build(a: Announcement): Utterance = when (a) {
        is Announcement.PaymentReceived -> {
            val (r, p) = splitRupees(a.amount)
            if (p > 0) Utterance(locale, "Received $r rupees and $p paise", listOf(
                VoiceToken.Chime, VoiceToken.Clip("received"), VoiceToken.Number(r), VoiceToken.Clip("rupees"),
                VoiceToken.Clip("and"), VoiceToken.Number(p), VoiceToken.Clip("paise")))
            else Utterance(locale, "Received $r rupees", listOf(
                VoiceToken.Chime, VoiceToken.Clip("received"), VoiceToken.Number(r), VoiceToken.Clip("rupees")))
        }
        is Announcement.Token -> {
            val counter = a.counter
            if (counter.isNullOrBlank()) Utterance(locale, "Token number ${a.number}", listOf(
                VoiceToken.Chime, VoiceToken.Clip("token_number"), VoiceToken.Number(a.number.toLong())))
            else Utterance(locale, "Token number ${a.number}, counter $counter", listOf(
                VoiceToken.Chime, VoiceToken.Clip("token_number"), VoiceToken.Number(a.number.toLong()),
                VoiceToken.Clip("counter"), counterToken(counter)))
        }
        is Announcement.Custom -> Utterance(locale, a.text, listOf(VoiceToken.Text(a.text)))
        Announcement.Test -> Utterance(locale, "Sound check OK", listOf(VoiceToken.Chime, VoiceToken.Clip("test")))
    }
}

private fun counterToken(counter: String): VoiceToken =
    counter.trim().toLongOrNull()?.let { VoiceToken.Number(it) } ?: VoiceToken.Text(counter)

/**
 * Splits a number into clip keys using the Indian system, so a recorded voice pack needs only
 * ~105 number clips: n_0 ... n_99, "hundred", "thousand", "lakh", "crore".
 *
 *   7        -> [n_7]
 *   250      -> [n_2, hundred, n_50]
 *   1250     -> [n_1, thousand, n_2, hundred, n_50]
 *   1,25,000 -> [n_1, lakh, n_25, thousand]
 *
 * Hindi has a unique word for every number 0-99 (इक्यावन = 51), which is why we use n_0..n_99
 * instead of tens + units. English packs simply record "fifty one" as one clip.
 */
object IndianNumbers {
    fun clipKeys(n: Long): List<String> {
        require(n >= 0) { "negative" }
        if (n == 0L) return listOf("n_0")
        val out = ArrayList<String>()
        var rest = n
        val crore = rest / 10_000_000; rest %= 10_000_000
        val lakh = rest / 100_000; rest %= 100_000
        val thousand = rest / 1000; rest %= 1000
        val hundred = rest / 100; rest %= 100
        if (crore > 0) { out.addAll(clipKeys(crore)); out.add("crore") }
        if (lakh > 0) { out.add("n_$lakh"); out.add("lakh") }
        if (thousand > 0) { out.add("n_$thousand"); out.add("thousand") }
        if (hundred > 0) { out.add("n_$hundred"); out.add("hundred") }
        if (rest > 0) out.add("n_$rest")
        return out
    }

    /** Every clip key a complete voice pack should contain (for the pack checker tool and docs). */
    fun allClipKeys(): List<String> =
        (0..99).map { "n_$it" } + listOf("hundred", "thousand", "lakh", "crore") +
            listOf("chime", "rupees", "paise", "received", "and", "token_number", "counter", "test")
}
