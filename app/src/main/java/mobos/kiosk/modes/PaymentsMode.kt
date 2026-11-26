package mobos.kiosk.modes

import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import mobos.kiosk.core.Prefs
import mobos.kiosk.logic.device.ModeIds
import mobos.kiosk.logic.device.ModeSpec
import mobos.kiosk.logic.payments.History
import mobos.kiosk.logic.payments.PaymentRecord
import mobos.kiosk.logic.payments.UpiQr
import mobos.kiosk.payments.PaymentHub
import mobos.kiosk.ui.C
import mobos.kiosk.ui.HostActivity
import mobos.kiosk.ui.Qr
import mobos.kiosk.ui.card
import mobos.kiosk.ui.column
import mobos.kiosk.ui.dp
import mobos.kiosk.ui.label
import mobos.kiosk.ui.row
import mobos.kiosk.ui.visible
import mobos.kiosk.ui.weight

/**
 * PAYMENTS MODE ("payments"): the soundbox.
 * Announces every UPI payment (all apps + optional bank SMS) and shows the history grouped by
 * date: Today / Yesterday / Tue, 24 Nov 2026, each row = time, payer name, amount.
 * The shop QR is OFF by default (setup panel "Show my UPI QR" turns it on).
 */
class PaymentsMode : Mode {
    override val spec = ModeSpec(ModeIds.PAYMENTS, sms = true, notifications = true)
    override fun title(language: String) = if (language == "hi") "पेमेंट साउंडबॉक्स" else "Payments soundbox"

    private lateinit var host: HostActivity
    private lateinit var status: TextView
    private lateinit var total: TextView
    private lateinit var count: TextView
    private lateinit var qrBox: LinearLayout
    private lateinit var qrImage: ImageView
    private lateinit var list: LinearLayout
    private var shownSignature = ""
    private var qrFor = ""

    override fun createView(host: HostActivity): View {
        this.host = host
        val col = host.column(12)
        status = host.label("", 15f).apply { setOnClickListener { host.openNotificationAccess() } }
        col.addView(status)

        val today = host.card()
        today.addView(host.label(if (lang() == "hi") "आज की कमाई" else "Today", 16f, color = C.MUTED))
        total = host.label("₹0", 46f, bold = true, color = C.GREEN)
        today.addView(total)
        count = host.label("", 15f, color = C.MUTED)
        today.addView(count)
        col.addView(today)

        qrBox = host.card().apply { gravity = Gravity.CENTER_HORIZONTAL }
        qrImage = ImageView(host)
        qrBox.addView(qrImage, LinearLayout.LayoutParams(host.dp(200), host.dp(200)))
        qrBox.addView(host.label(if (lang() == "hi") "स्कैन करके भुगतान करें" else "Scan to pay", 15f).apply { gravity = Gravity.CENTER })
        col.addView(qrBox)

        list = host.column(0)
        col.addView(list)
        shownSignature = ""
        return ScrollView(host).apply { addView(col) }
    }

    private fun lang() = Prefs(host).language

    override fun refresh() {
        val ok = PaymentHub.hasNotificationAccess(host)
        val hi = lang() == "hi"
        status.text = when {
            ok -> if (hi) "✅ भुगतान सुन रहा है" else "✅ Listening for payments"
            else -> if (hi) "❌ नोटिफिकेशन एक्सेस बंद है। चालू करने के लिए यहाँ टैप करें।" else "❌ Notification access is OFF. Tap here to turn it on."
        }
        status.setTextColor(if (ok) C.GREEN else C.RED)

        val prefs = Prefs(host)
        val showQr = prefs.showQr && UpiQr.isValidUpiId(prefs.upiId)
        qrBox.visible(showQr)
        if (showQr && qrFor != prefs.upiId + prefs.shopName) {
            qrFor = prefs.upiId + prefs.shopName
            qrImage.setImageBitmap(Qr.bitmap(UpiQr.build(prefs.upiId, prefs.shopName), host.dp(200)))
        }

        val records = PaymentHub.recent(host, days = 7)
        val sig = "${records.size}:${records.firstOrNull()?.id}:$hi:${History.dayKey(System.currentTimeMillis())}"
        if (sig == shownSignature) return
        shownSignature = sig

        val sections = History.group(records, System.currentTimeMillis(), lang())
        val today = sections.firstOrNull { it.dateKey == History.dayKey(System.currentTimeMillis()) }
        total.text = "₹" + History.formatInr(today?.total ?: 0.0)
        count.text = if (hi) "${today?.count ?: 0} भुगतान" else "${today?.count ?: 0} payments"

        list.removeAllViews()
        if (sections.isEmpty()) {
            list.addView(host.label(if (hi) "अभी कोई भुगतान नहीं" else "No payments yet", 15f, color = C.MUTED).apply {
                setPadding(0, host.dp(16), 0, 0)
            })
            return
        }
        var rows = 0
        for (s in sections) {
            val head = host.row().apply { setPadding(0, host.dp(18), 0, host.dp(4)) }
            head.addView(host.label(s.label, 17f, bold = true).weight(1f))
            head.addView(host.label("₹" + History.formatInr(s.total) + "  ·  " + s.count, 15f, color = C.MUTED))
            list.addView(head)
            val dayCard = host.card().apply { setPadding(host.dp(12), host.dp(4), host.dp(12), host.dp(4)) }
            for (r in s.items) {
                if (rows++ > 200) break
                dayCard.addView(rowFor(r, hi))
            }
            list.addView(dayCard)
        }
    }

    private fun rowFor(r: PaymentRecord, hi: Boolean): View {
        val line = host.row().apply { setPadding(0, host.dp(8), 0, host.dp(8)) }
        line.addView(host.label(History.timeLabel(r.timeMillis), 14f, color = C.MUTED).apply {
            minWidth = host.dp(78)
        })
        val who = host.column(0)
        val name = r.payer ?: if (hi) "ग्राहक" else "Customer"
        who.addView(host.label(if (r.test) "$name (test)" else name, 16f))
        who.addView(host.label(r.source, 12f, color = C.MUTED))
        line.addView(who.weight(1f))
        line.addView(host.label("₹" + History.formatInr(r.amount), 18f, bold = true,
            color = if (r.test) C.MUTED else C.GREEN).apply { setTypeface(typeface, Typeface.BOLD) })
        return line
    }

    override fun onPayment(record: PaymentRecord) = refresh()
}
