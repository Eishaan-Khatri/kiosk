package mobos.kiosk.payments

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import mobos.kiosk.core.EventLog
import mobos.kiosk.core.Prefs
import mobos.kiosk.core.UiBus
import mobos.kiosk.logic.payments.Dedupe
import mobos.kiosk.logic.payments.History
import mobos.kiosk.logic.payments.Payment
import mobos.kiosk.logic.payments.PaymentRecord
import mobos.kiosk.logic.voice.Announcement
import mobos.kiosk.modes.ModeRegistry
import mobos.kiosk.voice.Voice
import java.util.Calendar

/**
 * The one place every payment goes through, whichever way it arrived:
 *
 *   PaymentListenerService (UPI app notification) ─┐
 *   SmsReceiver (bank SMS backup)                  ├─> PaymentHub.onPayment
 *   "Test payment" button                          ─┘      -> dedupe -> save -> speak -> tell the screen
 *
 * Modes that don't use payments (e.g. token screen) never get here because their spec doesn't
 * ask for notifications/SMS, so the listener ignores everything.
 */
object PaymentHub {
    private val dedupe = Dedupe()
    @Volatile private var lastRecord: PaymentRecord? = null
    private val listeners = LinkedHashSet<(PaymentRecord) -> Unit>()

    fun init(ctx: Context) { PaymentDb.get(ctx) }

    /** Returns true if it was announced (not a duplicate). */
    fun onPayment(ctx: Context, p: Payment, channel: Dedupe.Channel, test: Boolean = false): Boolean {
        val spec = ModeRegistry.get(Prefs(ctx).mode).spec
        if (!test && !(spec.notifications || spec.sms)) return false
        if (!test && !dedupe.shouldAnnounce(p.amount, channel, p.source, p.ref)) {
            EventLog.add("payment", "duplicate ignored: ${p.amount} from ${p.source}")
            return false
        }
        val rec = PaymentDb.get(ctx).insert(p, test)
        lastRecord = rec
        Voice.say(ctx, Announcement.PaymentReceived(p.amount))
        val copy = synchronized(this) { listeners.toList() }
        android.os.Handler(android.os.Looper.getMainLooper()).post { copy.forEach { it(rec) } }
        UiBus.post()
        return true
    }

    @Synchronized fun addListener(l: (PaymentRecord) -> Unit) { listeners.add(l) }
    @Synchronized fun removeListener(l: (PaymentRecord) -> Unit) { listeners.remove(l) }

    fun last(): PaymentRecord? = lastRecord

    fun recent(ctx: Context, days: Int = 30): List<PaymentRecord> =
        PaymentDb.get(ctx).since(startOfDay(System.currentTimeMillis()) - (days - 1) * 86_400_000L)

    /** (count, total) for today, test payments excluded. */
    fun todaySummary(ctx: Context): Pair<Int, Double> {
        val today = History.group(PaymentDb.get(ctx).since(startOfDay(System.currentTimeMillis())), System.currentTimeMillis())
            .firstOrNull()
        return (today?.count ?: 0) to (today?.total ?: 0.0)
    }

    fun clearAll(ctx: Context) { PaymentDb.get(ctx).clearAll(); lastRecord = null; UiBus.post() }
    fun trimOldData(ctx: Context) = try { PaymentDb.get(ctx).trim() } catch (_: Exception) { }

    fun hasNotificationAccess(ctx: Context): Boolean {
        val enabled = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
        return enabled.contains(ctx.packageName)
    }

    /** Some phones (Xiaomi/MIUI especially) silently disconnect listeners. Ask Android to reconnect. */
    fun rebindListener(ctx: Context) {
        if (!hasNotificationAccess(ctx)) return
        try {
            NotificationListenerService.requestRebind(ComponentName(ctx, PaymentListenerService::class.java))
        } catch (_: Exception) { }
    }

    private fun startOfDay(t: Long): Long = Calendar.getInstance().apply {
        timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}
