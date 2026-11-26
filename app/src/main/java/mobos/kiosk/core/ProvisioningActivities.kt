package mobos.kiosk.core

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/** Android 10+ QR setup asks: work profile or fully managed? We answer: fully managed device. */
class ProvisioningModeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val result = Intent().putExtra("android.app.extra.PROVISIONING_MODE", 1) // PROVISIONING_MODE_FULLY_MANAGED_DEVICE
        AdminReceiver.extrasFrom(intent)?.let {
            result.putExtra("android.app.extra.PROVISIONING_ADMIN_EXTRAS_BUNDLE", it)
        }
        setResult(RESULT_OK, result)
        finish()
    }
}

/** Android 10+ QR setup: "apply your policies now", then setup continues. */
class PolicyComplianceActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        EventLog.init(this)
        AdminReceiver.applyExtras(this, AdminReceiver.extrasFrom(intent))
        Hardening.applyAll(this)
        WatchdogJob.schedule(this)
        setResult(RESULT_OK)
        finish()
    }
}
