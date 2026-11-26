package mobos.kiosk.logic.payments

/**
 * Reads bank credit SMS, as a backup for when the UPI app's notification doesn't come.
 *
 * Trust rules (SECURITY, keep them):
 * - Sender must be a bank's registered header like "AX-HDFCBK" or "JD-SBIUPI-S".
 *   Normal phone numbers are always rejected (anyone can send an SMS from a number).
 * - The header must contain a known bank code ([BANK_CODES]).
 * - The text must say credited/received and mention UPI/IMPS/VPA/account,
 *   and must not look like a debit, OTP, offer, loan, refund or "will be credited".
 *
 * Returns the payment with [Payment.ref] = the 12-digit UPI reference if present.
 */
object SmsParser {

    /** TRAI header: 2-letter operator prefix, 3-8 letter/digit sender, optional -S/-T/-P/-G suffix. */
    private val HEADER = Regex("""^(?:[A-Z]{2}-)?([A-Z0-9]{3,8})(?:-[A-Z])?$""")

    val BANK_CODES = listOf(
        "HDFC", "SBI", "ICICI", "AXIS", "KOTAK", "KMB", "PNB", "BOB", "BARODA", "CANARA", "CNRB",
        "UNION", "UBOI", "IDFC", "YES", "INDUS", "IDBI", "FEDERAL", "FEDBNK", "BOI", "CBOI", "CENTBK",
        "IOB", "INDBNK", "UCO", "PSB", "AUBANK", "AUSFB", "RBL", "DBS", "CITI", "HSBC", "SCB",
        "PAYTM", "PPBL", "AIRBNK", "AIRTEL", "JIOPBK", "JIOPAY", "FINO", "EQUITAS", "UJJIVN", "KVB",
        "CUB", "SIB", "TMB", "DCB", "BANDHN", "JKB", "KARB", "UPI",
    )

    private val CREDIT = Regex("""credited|received|deposited|\bcr\b""", RegexOption.IGNORE_CASE)
    private val CHANNEL = Regex("""upi|imps|vpa|a/c|acct|account""", RegexOption.IGNORE_CASE)
    private val NOT_A_CREDIT = Regex(
        """debited|\bdr\b|withdrawn|spent|\bpaid to|sent to|\botp\b|one time password|verification code|""" +
            """offer|cashback|reward|loan|\bemi\b|pre-?approved|refund|revers|will be credited|""" +
            """request|due\b|declined|failed""",
        RegexOption.IGNORE_CASE
    )
    /** 12-digit UPI reference number (UTR). */
    private val REF = Regex("""(?<!\d)(\d{12})(?!\d)""")
    private val PAYER = Regex(
        """\b(?:from|by|trf from)\s+([A-Za-z][A-Za-z .]{1,39}?)(?:\s+(?:on|via|ref|refno|upi)\b|[.,\n(]|$)""",
        RegexOption.IGNORE_CASE
    )
    /** Axis style: "UPI/P2A/432112345678/RAMESH". */
    private val PAYER_UPI_PATH = Regex("""UPI/P2[AM]/\d{12}/([A-Za-z][A-Za-z ]{1,30}[A-Za-z])""", RegexOption.IGNORE_CASE)

    fun isBankSender(sender: String): Boolean {
        val m = HEADER.matchEntire(sender.trim().uppercase()) ?: return false
        val id = m.groupValues[1]
        if (id.none { it.isLetter() }) return false
        return BANK_CODES.any { id.contains(it) }
    }

    /** True if the SMS is worth keeping in the debug log (credit-like, never OTPs). */
    fun isLoggable(sender: String, body: String): Boolean {
        if (!isBankSender(sender)) return false
        if (body.contains("otp", true) || body.contains("password", true) || body.contains("code", true)) return false
        return body.contains("credit", true) || body.contains("received", true)
    }

    fun parse(sender: String, body: String): Payment? {
        if (!isBankSender(sender)) return null
        if (!CREDIT.containsMatchIn(body)) return null
        if (!CHANNEL.containsMatchIn(body)) return null
        if (NOT_A_CREDIT.containsMatchIn(body)) return null

        val amount = PaymentParser.parseAmount(body) ?: return null

        val payer = (PAYER_UPI_PATH.find(body) ?: PAYER.find(body))?.groupValues?.get(1)
            ?.let(PaymentParser::cleanName)
        val ref = REF.find(body)?.groupValues?.get(1)
        val bank = sender.trim().uppercase().let { if (it.length > 3 && it[2] == '-') it.substring(3) else it }
            .substringBefore("-")
        return Payment(amount, "Bank SMS ($bank)", payer, ref)
    }
}
