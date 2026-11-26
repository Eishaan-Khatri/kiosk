package mobos.kiosk.modes

import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import mobos.kiosk.core.Prefs
import mobos.kiosk.logic.device.ModeIds
import mobos.kiosk.logic.device.ModeSpec
import mobos.kiosk.logic.payments.History
import mobos.kiosk.logic.payments.PaymentRecord
import mobos.kiosk.logic.payments.UpiQr
import mobos.kiosk.ui.C
import mobos.kiosk.ui.HostActivity
import mobos.kiosk.ui.Qr
import mobos.kiosk.ui.column
import mobos.kiosk.ui.dp
import mobos.kiosk.ui.label
import mobos.kiosk.ui.visible

/**
 * CUSTOMER DISPLAY MODE ("customer_display"): a screen facing the customer.
 *  - Idle: shop name, big UPI QR ("Scan to pay"), and an offers line (setup panel / policy "message").
 *  - When a payment arrives: full green screen "₹250 received ✓ Thank you" for 15 s, plus the voice.
 * Future: show the bill and amount to pay (from a billing mode on another phone).
 */
class CustomerDisplayMode : Mode {
    override val spec = ModeSpec(ModeIds.CUSTOMER_DISPLAY, sms = true, notifications = true)
    override fun title(language: String) = if (language == "hi") "ग्राहक डिस्प्ले" else "Customer display"

    private lateinit var host: HostActivity
    private lateinit var idle: LinearLayout
    private lateinit var shop: TextView
    private lateinit var qr: ImageView
    private lateinit var qrHint: TextView
    private lateinit var offer: TextView
    private lateinit var paid: LinearLayout
    private lateinit var paidAmount: TextView
    private lateinit var paidName: TextView
    private val main = Handler(Looper.getMainLooper())
    private val backToIdle = Runnable { paid.visible(false); idle.visible(true) }
    private var qrFor = ""

    override fun createView(host: HostActivity): View {
        this.host = host
        val root = FrameLayout(host)
        idle = host.column(20).apply { gravity = Gravity.CENTER_HORIZONTAL }
        shop = host.label("", 30f, bold = true).apply { gravity = Gravity.CENTER }
        idle.addView(shop)
        qr = ImageView(host)
        idle.addView(qr, LinearLayout.LayoutParams(host.dp(280), host.dp(280)).apply { topMargin = host.dp(16) })
        qrHint = host.label("", 20f).apply { gravity = Gravity.CENTER }
        idle.addView(qrHint)
        offer = host.label("", 20f, bold = true, color = Color.rgb(170, 70, 0)).apply {
            gravity = Gravity.CENTER; setPadding(0, host.dp(24), 0, 0)
        }
        idle.addView(offer)
        root.addView(idle)

        paid = host.column(20).apply {
            gravity = Gravity.CENTER
            setBackgroundColor(C.GREEN)
            visible(false)
        }
        paid.addView(host.label("✓", 90f, bold = true, color = Color.WHITE).apply { gravity = Gravity.CENTER })
        paidAmount = host.label("", 56f, bold = true, color = Color.WHITE).apply { gravity = Gravity.CENTER }
        paid.addView(paidAmount)
        paidName = host.label("", 22f, color = Color.WHITE).apply { gravity = Gravity.CENTER }
        paid.addView(paidName)
        root.addView(paid, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        return root
    }

    override fun refresh() {
        val p = Prefs(host)
        val hi = p.language == "hi"
        shop.text = p.shopName.ifEmpty { if (hi) "स्वागत है" else "Welcome" }
        val hasQr = UpiQr.isValidUpiId(p.upiId)
        qr.visible(hasQr)
        qrHint.text = if (hasQr) (if (hi) "स्कैन करके भुगतान करें" else "Scan to pay with any UPI app")
                      else (if (hi) "सेटअप में UPI ID डालें" else "Add your UPI ID in setup")
        if (hasQr && qrFor != p.upiId + p.shopName) {
            qrFor = p.upiId + p.shopName
            qr.setImageBitmap(Qr.bitmap(UpiQr.build(p.upiId, p.shopName), host.dp(280)))
        }
        offer.text = p.message
        offer.visible(p.message.isNotEmpty())
    }

    override fun onPayment(record: PaymentRecord) {
        val hi = Prefs(host).language == "hi"
        paidAmount.text = "₹" + History.formatInr(record.amount)
        paidName.text = (record.payer?.let { "$it  ·  " } ?: "") + (if (hi) "धन्यवाद!" else "Thank you!")
        idle.visible(false); paid.visible(true)
        main.removeCallbacks(backToIdle)
        main.postDelayed(backToIdle, 15_000)
    }

    override fun onHide() { main.removeCallbacks(backToIdle) }
}
