package mobos.kiosk.logic.payments

/**
 * Turns a notification (package + title + text) into a [Payment], or null.
 *
 * SECURITY: only whitelisted packages are trusted. Any app can post a fake-looking
 * "₹500 received" notification, so the package name is always checked first, and Android
 * guarantees the package name of a notification cannot be spoofed by another app.
 *
 * To support a new UPI app: add its package name to [UPI_APPS] (find it in the Play Store URL,
 * e.g. play.google.com/store/apps/details?id=com.phonepe.app), then add a test case in
 * PaymentParserTest with a real notification text copied from the setup panel's "seen" log.
 */
object PaymentParser {

    /** UPI apps whose "received" notifications we trust. Package -> display name. */
    val UPI_APPS: Map<String, String> = linkedMapOf(
        "com.phonepe.app" to "PhonePe",
        "com.phonepe.app.business" to "PhonePe Business",
        "com.phonepe.merchant" to "PhonePe Business",
        "net.one97.paytm" to "Paytm",
        "com.paytm.business" to "Paytm Business",
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "com.google.android.apps.nbu.paisa.merchant" to "Google Pay Business",
        "in.org.npci.upiapp" to "BHIM",
        "in.amazon.mShop.android.shopping" to "Amazon Pay",
        "com.dreamplug.androidapp" to "CRED",
        "com.mobikwik_new" to "MobiKwik",
        "com.freecharge.android" to "Freecharge",
        "money.super.payments" to "super.money",
        "com.sbi.upi" to "SBI Pay",
        "com.csam.icici.bank.imobile" to "iMobile",
        "com.snapwork.hdfc" to "HDFC Bank",
        "com.axis.mobile" to "Axis Mobile",
        "com.kotak.mobile.banking" to "Kotak",
        "com.bharatpe.app" to "BharatPe",
    )

    internal val AMOUNT = Regex(
        """(?:₹|\brs\.?|\binr)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val CREDIT = Regex(
        """received|credited|paid you|sent you|has paid|प्राप्त|जमा""",
        RegexOption.IGNORE_CASE
    )
    private val NOT_A_CREDIT = Regex(
        """debited|you paid|paid to|sent to|payment to|request|cashback|reward|offer|""" +
            """failed|declined|pending|due\b|bill|recharge|expir|refund|scratch|won\b|loan|emi\b|""" +
            """collection|summary|settle""",
        RegexOption.IGNORE_CASE
    )
    private val PAYER_PAID_YOU = Regex("""^(.{2,40}?)\s+(?:has\s+)?(?:paid|sent)\s+you""", RegexOption.IGNORE_CASE)
    private val PAYER_FROM = Regex(
        """\bfrom\s+([A-Za-z][A-Za-z .]{1,39}?)(?:\s+(?:on|via|to|in|at|ref|upi)\b|[.,\n]|$)""",
        RegexOption.IGNORE_CASE
    )
    /** Hindi: "रमेश से" (from Ramesh). */
    private val PAYER_HINDI = Regex("""(?m)^\s*([^\s₹\d]{2,30}(?: [^\s₹\d]{2,30})?) से""")

    /** Biggest single UPI payment we will believe. Anything larger is almost surely a parse error. */
    const val MAX_AMOUNT = 500_000.0

    fun isWatched(pkg: String, extra: Collection<String> = emptyList()) = pkg in UPI_APPS || pkg in extra

    /**
     * @param extraApps extra package names allowed by the remote policy (display name = package).
     */
    fun parse(pkg: String, title: String, text: String, extraApps: Collection<String> = emptyList()): Payment? {
        val appName = UPI_APPS[pkg] ?: (if (pkg in extraApps) pkg else return null)

        val full = "$title\n$text"
        if (!CREDIT.containsMatchIn(full)) return null
        if (NOT_A_CREDIT.containsMatchIn(full)) return null

        val amount = parseAmount(full) ?: return null

        val payer = (PAYER_PAID_YOU.find(full.trim()) ?: PAYER_FROM.find(full) ?: PAYER_HINDI.find(full))
            ?.groupValues?.get(1)?.trim()
            ?.let(::cleanName)

        return Payment(amount, appName, payer)
    }

    /** First ₹ / Rs / INR amount in the text, or null if none or out of range. */
    fun parseAmount(text: String): Double? {
        val amountText = AMOUNT.find(text)?.groupValues?.get(1) ?: return null
        val amount = amountText.replace(",", "").toDoubleOrNull() ?: return null
        if (amount <= 0.0 || amount > MAX_AMOUNT) return null
        return amount
    }

    /** Drops junk that is not a person's name. Returns null if nothing usable is left. */
    internal fun cleanName(raw: String): String? {
        val s = raw.trim().trim('.', ',', ':', '-').trim()
        if (s.length < 2) return null
        if (s.contains('₹') || s.any { it.isDigit() }) return null
        val lower = s.lowercase()
        if (lower in setOf("vpa", "a", "upi", "your bank", "bank", "you")) return null
        return s
    }
}
