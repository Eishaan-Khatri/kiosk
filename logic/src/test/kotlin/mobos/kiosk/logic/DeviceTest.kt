package mobos.kiosk.logic

import mobos.kiosk.logic.device.Battery
import mobos.kiosk.logic.device.Compat
import mobos.kiosk.logic.device.Firewall
import mobos.kiosk.logic.device.ModeSpec
import mobos.kiosk.logic.device.Restrictions
import mobos.kiosk.logic.device.Updates
import mobos.kiosk.logic.policy.UpdateInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceTest {
    private val payments = ModeSpec("payments", sms = true, notifications = true)

    @Test fun lockedPlan() {
        val p = Restrictions.plan(payments, locked = true, sdk = 30, smsEnabled = false)
        assertTrue("no_debugging_features" in p.on)
        assertTrue("no_factory_reset" in p.on)
        assertTrue("no_safe_boot" in p.on)
        assertTrue("no_config_wifi" in p.on)
        assertTrue("no_sms" in p.on)               // SMS backup off -> SMS blocked
        assertTrue("no_unmute_microphone" in p.on)
        assertTrue(p.cameraDisabled)
        assertTrue(p.on.intersect(p.off).isEmpty())
        assertEquals(Restrictions.ALL.map { it.key }.toSet(), p.on + p.off)
    }

    @Test fun smsBackupAllowsSms() {
        assertFalse("no_sms" in Restrictions.plan(payments, true, 30, smsEnabled = true).on)
        // A mode that doesn't declare SMS never gets it, even if the switch is on.
        assertTrue("no_sms" in Restrictions.plan(ModeSpec("token"), true, 30, smsEnabled = true).on)
    }

    @Test fun oldSdkSkipsNewRestrictions() {
        val p = Restrictions.plan(payments, true, 24)
        assertFalse("no_system_error_dialogs" in p.on)   // needs 28
        assertFalse("no_bluetooth" in p.on)              // needs 26
        assertTrue("no_config_bluetooth" in p.on)
    }

    @Test fun maintenanceLiftsAll() {
        val p = Restrictions.plan(payments, locked = false, sdk = 30)
        assertTrue(p.on.isEmpty())
        assertFalse(p.cameraDisabled)
        assertFalse(p.statusBarDisabled)
    }

    @Test fun cameraMode() = assertFalse(Restrictions.plan(ModeSpec("cam", camera = true), true, 30).cameraDisabled)

    @Test fun compat() {
        val now = mobos.kiosk.logic.policy.PolicyParser.parseIsoUtc("2026-11-26")
        assertEquals(Compat.Tier.UNSUPPORTED, Compat.evaluate(23, null, now).tier)
        assertTrue(Compat.evaluate(24, "2019-01-05", now).forceFirewall)
        assertEquals(Compat.Tier.OLD, Compat.evaluate(27, null, now).tier)
        val ok = Compat.evaluate(33, "2026-10-01", now)
        assertEquals(Compat.Tier.OK, ok.tier); assertTrue(ok.warnings.isEmpty())
        assertEquals(1, Compat.evaluate(30, "2020-01-01", now).warnings.size)
    }

    @Test fun battery() {
        assertEquals(Battery.Level.OK, Battery.evaluate(320, Battery.HEALTH_GOOD, 80, true, 0).level)
        assertEquals(Battery.Level.WARN, Battery.evaluate(460, Battery.HEALTH_GOOD, 80, true, 0).level)
        assertEquals(Battery.Level.CRITICAL, Battery.evaluate(510, Battery.HEALTH_GOOD, 80, true, 0).level)
        assertEquals(Battery.Level.CRITICAL, Battery.evaluate(300, Battery.HEALTH_DEAD, 80, true, 0).level)
        assertEquals(Battery.Level.WARN, Battery.evaluate(300, Battery.HEALTH_GOOD, 100, true, 80).level)
        assertEquals(Battery.Level.WARN, Battery.evaluate(300, Battery.HEALTH_GOOD, 10, false, 0).level)
    }

    @Test fun updates() {
        val u = UpdateInfo(5, "https://x/a.apk", "a".repeat(64))
        assertFalse(Updates.shouldInstall(5, u, 0, null, null))
        assertTrue(Updates.shouldInstall(4, u, 0, null, null))
        assertTrue(Updates.shouldInstall(4, u, 150, 120, 240))
        assertFalse(Updates.shouldInstall(4, u, 600, 120, 240))
        assertTrue(Updates.inWindow(1430, 1380, 120))    // window wraps midnight
        assertTrue(Updates.inWindow(60, 1380, 120))
        assertFalse(Updates.inWindow(600, 1380, 120))
    }

    @Test fun firewall() {
        val a = Firewall.allowed("in.mobos.kiosk", payments, listOf("com.phonepe.app"), emptyList(), maintenance = false)
        assertTrue("com.google.android.gms" in a)
        assertTrue("com.phonepe.app" in a)
        assertFalse("com.android.vending" in a)
        assertTrue("com.android.vending" in Firewall.allowed("x", payments, emptyList(), emptyList(), true))
        assertFalse("com.phonepe.app" in Firewall.allowed("x", ModeSpec("token"), listOf("com.phonepe.app"), emptyList(), false))
    }
}
