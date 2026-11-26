package mobos.kiosk.payments

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import mobos.kiosk.core.EventLog
import mobos.kiosk.core.Prefs
import mobos.kiosk.logic.payments.Dedupe
import mobos.kiosk.logic.payments.SmsParser

/**
 * Bank SMS backup. Does nothing unless switched on in the setup panel (or by policy) AND the
 * current mode allows SMS. Only reads incoming SMS; never sends, deletes or stores personal SMS.
 * Only bank-header credit SMS are written to the "seen" log (never OTPs).
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        try {
            if (!Prefs(context).smsBackup) return
            val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
            // A long SMS arrives in several parts; join them per sender.
            val bySender = LinkedHashMap<String, StringBuilder>()
            for (m in parts) {
                if (m == null) continue
                val sender = m.originatingAddress ?: continue
                bySender.getOrPut(sender) { StringBuilder() }.append(m.messageBody ?: "")
            }
            for ((sender, body) in bySender) {
                val text = body.toString()
                if (!SmsParser.isBankSender(sender)) continue
                val payment = SmsParser.parse(sender, text)
                if (payment != null || SmsParser.isLoggable(sender, text)) {
                    PaymentDb.get(context).logSeen("SMS $sender", "", text, payment != null)
                }
                if (payment != null) PaymentHub.onPayment(context, payment, Dedupe.Channel.SMS)
            }
        } catch (e: Throwable) {
            EventLog.error("sms", "odd SMS", e)
        }
    }
}
