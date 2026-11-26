package mobos.kiosk.logic.payments

/**
 * A payment we believe was received.
 *
 * @param amount rupees, e.g. 250.5
 * @param source where we learned about it, shown to the shopkeeper ("PhonePe Business", "Bank SMS (HDFCBK)")
 * @param payer  the customer's name if the alert included one, else null
 * @param ref    12-digit UPI reference (UTR) when known; used to drop duplicates
 */
data class Payment(
    val amount: Double,
    val source: String,
    val payer: String?,
    val ref: String? = null,
)

/** A payment saved on the phone (one row in the history list). */
data class PaymentRecord(
    val id: Long,
    val timeMillis: Long,
    val amount: Double,
    val source: String,
    val payer: String?,
    val test: Boolean = false,
)
