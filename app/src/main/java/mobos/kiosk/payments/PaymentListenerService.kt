package mobos.kiosk.payments

import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import mobos.kiosk.core.EventLog
import mobos.kiosk.core.Prefs
import mobos.kiosk.logic.payments.Dedupe
import mobos.kiosk.logic.payments.PaymentParser

/**
 * Android calls this for every notification once "Notification access" is granted.
 * We only look at whitelisted UPI apps (PaymentParser.UPI_APPS + policy extras).
 *
 * READ-ONLY BY DESIGN (security): this class never calls cancelNotification,
 * snoozeNotification, notification actions/PendingIntents or anything call-related.
 * Keep it that way, so it can't be abused to hide OTPs or tap "approve" buttons.
 */
class PaymentListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        EventLog.add("listener", "connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        EventLog.add("listener", "disconnected, asking to rebind")
        try { requestRebind(ComponentName(this, PaymentListenerService::class.java)) } catch (_: Exception) { }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try { handle(sbn) } catch (e: Throwable) { EventLog.error("listener", "odd notification", e) }
    }

    private fun handle(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        val prefs = Prefs(this)
        val extra = prefs.extraPaymentApps
        if (!PaymentParser.isWatched(pkg, extra)) return
        // Sticky notifications like "Today's collection ₹2,300" are not new payments.
        if (sbn.isOngoing) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0) return

        val extras = n.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString() ?: ""
        if (title.isBlank() && text.isBlank()) return

        val payment = PaymentParser.parse(pkg, title, text, extra)
        PaymentDb.get(this).logSeen(pkg, title, text, payment != null)
        if (payment == null) return
        PaymentHub.onPayment(this, payment, Dedupe.Channel.APP)
    }
}
