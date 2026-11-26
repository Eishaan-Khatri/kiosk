package mobos.kiosk.logic.payments

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Builds and reads UPI payment links ("upi://pay?pa=shop@okaxis&pn=Sharma%20Store&cu=INR").
 *
 * - [build] makes the text inside the QR the customer display shows.
 * - [parse] reads a scanned UPI QR. Today the shop's UPI ID is typed in the setup panel; a future
 *   "scan your existing QR sticker" feature only needs a camera scanner that hands the scanned
 *   text to [parse] and saves the result as the shop UPI ID (see docs/FUTURE.md).
 */
object UpiQr {
    data class Info(val upiId: String, val name: String?, val amount: Double?)

    private val UPI_ID = Regex("""^[A-Za-z0-9._-]{2,256}@[A-Za-z][A-Za-z0-9.-]{1,64}$""")

    fun isValidUpiId(id: String) = UPI_ID.matches(id.trim())

    fun build(upiId: String, shopName: String?, amount: Double? = null): String {
        require(isValidUpiId(upiId)) { "bad UPI id" }
        val sb = StringBuilder("upi://pay?pa=").append(enc(upiId.trim()))
        if (!shopName.isNullOrBlank()) sb.append("&pn=").append(enc(shopName.trim()))
        if (amount != null && amount > 0) sb.append("&am=").append(String.format(java.util.Locale.US, "%.2f", amount))
        sb.append("&cu=INR")
        return sb.toString()
    }

    fun parse(text: String): Info? {
        val t = text.trim()
        if (!t.startsWith("upi://pay", ignoreCase = true)) return null
        val q = t.substringAfter('?', "")
        val params = q.split('&').mapNotNull {
            val k = it.substringBefore('=', "")
            if (k.isEmpty()) null else k.lowercase() to dec(it.substringAfter('=', ""))
        }.toMap()
        val pa = params["pa"]?.trim() ?: return null
        if (!isValidUpiId(pa)) return null
        return Info(pa, params["pn"]?.takeIf { it.isNotBlank() }, params["am"]?.toDoubleOrNull())
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    private fun dec(s: String) = try { URLDecoder.decode(s, "UTF-8") } catch (_: Exception) { s }
}
