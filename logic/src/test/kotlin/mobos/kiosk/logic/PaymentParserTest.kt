package mobos.kiosk.logic

import mobos.kiosk.logic.payments.Dedupe
import mobos.kiosk.logic.payments.PaymentParser
import mobos.kiosk.logic.payments.SmsParser
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Parser + duplicate filter tests. When a UPI app changes its wording:
 *  1. Copy the exact title/text from the setup panel -> "Notifications seen" list.
 *  2. Add a line here with the expected amount (or null if it must be ignored).
 *  3. Run LOGIC_ONLY=1 ./gradlew :logic:test, fix the regex in PaymentParser until green.
 */
class PaymentParserTest {
    private fun app(pkg: String, title: String, text: String) = PaymentParser.parse(pkg, title, text)?.amount
    private fun sms(sender: String, body: String) = SmsParser.parse(sender, body)?.amount

    @Test fun gpayPaidYou() = assertEquals(500.0, app("com.google.android.apps.nbu.paisa.user", "Ramesh Kumar paid you ₹500.00", ""))
    @Test fun phonepeReceived() = assertEquals(1250.0, app("com.phonepe.app", "Received ₹1,250 from SURESH", "Money credited to your bank account"))
    @Test fun paytmBusiness() = assertEquals(20.0, app("com.paytm.business", "₹20 received", "Received ₹20 from Anil via UPI"))
    @Test fun collectionSummaryIgnored() = assertEquals(null, app("com.paytm.business", "Today's collection", "₹2,300 received today in 12 payments"))
    @Test fun youPaidIgnored() = assertEquals(null, app("net.one97.paytm", "Payment successful", "You paid ₹300 to Ramesh"))
    @Test fun requestIgnored() = assertEquals(null, app("com.phonepe.app", "Money request", "Ramesh requested ₹500"))
    @Test fun cashbackIgnored() = assertEquals(null, app("com.phonepe.app", "Cashback received", "You won ₹10 cashback"))
    @Test fun fakeAppIgnored() = assertEquals(null, app("com.fake.app", "Received ₹999", "from X"))
    @Test fun hindi() = assertEquals(75.0, app("in.org.npci.upiapp", "₹ 75 प्राप्त हुए", "रमेश से"))
    @Test fun rsPrefix() = assertEquals(40.0, app("com.phonepe.app", "Rs. 40 received", "from Amit"))
    @Test fun tooBigIgnored() = assertEquals(null, app("com.phonepe.app", "Received ₹9,99,999", "from X"))
    @Test fun extraAppFromPolicy() = assertEquals(60.0,
        PaymentParser.parse("com.newbank.upi", "Received ₹60", "from Raj", listOf("com.newbank.upi"))?.amount)

    @Test fun payerNames() {
        assertEquals("Ramesh Kumar", PaymentParser.parse("com.google.android.apps.nbu.paisa.user", "Ramesh Kumar paid you ₹500.00", "")?.payer)
        assertEquals("SURESH", PaymentParser.parse("com.phonepe.app", "Received ₹1,250 from SURESH", "Money credited")?.payer)
        assertEquals("Anil", PaymentParser.parse("com.paytm.business", "₹20 received", "Received ₹20 from Anil via UPI")?.payer)
        assertEquals("रमेश", PaymentParser.parse("in.org.npci.upiapp", "₹ 75 प्राप्त हुए", "रमेश से")?.payer)
        assertEquals(null, PaymentParser.parse("com.paytm.business", "₹20 received", "Money added to bank")?.payer)
    }

    @Test fun smsAccepted() {
        assertEquals(500.0, sms("AX-HDFCBK", "Money Received - INR 500.00 in your HDFC Bank A/c xx1234 on 26-11-26 by A/c linked to VPA abc@ybl (UPI Ref No 432112345678)."))
        assertEquals(500.0, sms("JD-SBIUPI-S", "Dear UPI user A/C X1234 credited by Rs500.00 on date 26Nov26 trf from RAMESH Refno 432112345678. -SBI"))
        assertEquals(1200.5, sms("VM-ICICIT", "Dear Customer, Acct XX123 is credited with Rs 1,200.50 on 26-Nov-26 from abc@ybl. UPI:432112345678-ICICI Bank."))
        assertEquals(250.0, sms("AD-AXISBK", "INR 250.00 credited to A/c no. XX1234 on 26-11-26 at 10:00:00 IST. Info- UPI/P2A/432112345678/RAMESH. Avl Bal INR 10,250.00"))
        assertEquals(99.0, sms("BP-KOTAKB", "Received Rs.99.00 in your Kotak Bank a/c X1234 from abc@ybl on 26-11-26.UPI Ref:432112345678."))
        assertEquals(40.0, sms("HDFCBK", "Money Received - INR 40.00 in your HDFC Bank A/c xx1234 by VPA abc@ybl (UPI Ref No 432112345679)."))
        assertEquals(41.0, sms("ax-hdfcbk", "Money Received - INR 41.00 in your HDFC Bank A/c xx1234 by VPA abc@ybl."))
    }

    @Test fun smsRejected() {
        assertEquals(null, sms("+919812345678", "Rs.450.00 credited to a/c XX1234 by VPA abc@ybl"))
        assertEquals(null, sms("9812345678", "Rs.450.00 credited to a/c XX1234 by VPA abc@ybl"))
        assertEquals(null, sms("AD-AMAZON", "Rs.450.00 credited to a/c XX1234 via UPI"))
        assertEquals(null, sms("JD-SBIUPI-S", "Dear UPI user A/C X1234 debited by 100.0 on date 26Nov26 trf to SHOP Refno 432112345678"))
        assertEquals(null, sms("AX-HDFCBK", "Sent Rs.300.00 From HDFC Bank A/C x1234 To RAMESH On 26/11/26 Ref 432112345678 Not You? Call 18002586161"))
        assertEquals(null, sms("AX-HDFCBK", "OTP for UPI transaction of Rs 500 to be credited is 123456. Do not share."))
        assertEquals(null, sms("AX-HDFCBK", "Get Rs 5,00,000 pre-approved loan credited to your account instantly via UPI!"))
        assertEquals(null, sms("AX-HDFCBK", "Refund of Rs 200.00 credited to your A/c xx1234 via UPI"))
        assertEquals(null, sms("AX-HDFCBK", "Rs 200.00 will be credited to your A/c xx1234 via UPI"))
        assertEquals(null, sms("AX-HDFCBK", "Your A/c xx1234 has been credited via UPI."))
        assertEquals(null, sms("AX-HDFCBK", "Avl Bal in A/c xx1234 is INR 10,000.00 on 26-11-26"))
    }

    @Test fun smsDetails() {
        val p = SmsParser.parse("AX-HDFCBK", "Money Received - INR 500.00 in your HDFC Bank A/c xx1234 by VPA abc@ybl (UPI Ref No 432112345678).")!!
        assertEquals("432112345678", p.ref)
        assertEquals("Bank SMS (HDFCBK)", p.source)
        assertEquals("SBIUPI", SmsParser.parse("JD-SBIUPI-S", "Dear UPI user A/C X1234 credited by Rs500.00 trf from RAMESH Refno 432112345678")!!.source.removePrefix("Bank SMS (").removeSuffix(")"))
        assertEquals("RAMESH", SmsParser.parse("AD-AXISBK", "INR 250.00 credited to A/c no. XX1234. Info- UPI/P2A/432112345678/RAMESH. Avl Bal INR 10")!!.payer)
        assertEquals(false, SmsParser.isLoggable("AX-HDFCBK", "Your OTP is 1234 for credit card"))
        assertEquals(true, SmsParser.isLoggable("AX-HDFCBK", "Rs 5 credited"))
    }

    @Test fun dedupe() {
        var t = 0L
        val d = Dedupe { t }
        val app = Dedupe.Channel.APP; val sms = Dedupe.Channel.SMS
        assertEquals(true, d.shouldAnnounce(50.0, app, "PhonePe", null))
        t = 30_000; assertEquals(false, d.shouldAnnounce(50.0, sms, "Bank SMS (HDFCBK)", "111111111111"))
        t = 40_000; assertEquals(true, d.shouldAnnounce(50.0, app, "PhonePe", null))
        t = 50_000; assertEquals(false, d.shouldAnnounce(50.0, sms, "Bank SMS (HDFCBK)", "222222222222"))
        t = 51_000; assertEquals(false, d.shouldAnnounce(50.0, app, "PhonePe", null))
        t = 60_000; assertEquals(true, d.shouldAnnounce(80.0, sms, "Bank SMS (SBIUPI)", "333333333333"))
        t = 70_000; assertEquals(false, d.shouldAnnounce(80.0, app, "Google Pay", null))
        t = 75_000; assertEquals(false, d.shouldAnnounce(80.0, sms, "Bank SMS (SBIUPI)", "333333333333"))
        t = 300_000; assertEquals(true, d.shouldAnnounce(80.0, app, "Google Pay", null))
        t = 310_000; assertEquals(true, d.shouldAnnounce(81.0, sms, "Bank SMS (SBIUPI)", null))
    }
}
