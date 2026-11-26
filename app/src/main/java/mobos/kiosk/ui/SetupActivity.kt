package mobos.kiosk.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import mobos.kiosk.BuildConfig
import mobos.kiosk.core.DeviceOwner
import mobos.kiosk.core.EventLog
import mobos.kiosk.core.Hardening
import mobos.kiosk.core.Maintenance
import mobos.kiosk.core.OwnerRemoval
import mobos.kiosk.core.Prefs
import mobos.kiosk.core.RemoteSync
import mobos.kiosk.core.WatchdogJob
import mobos.kiosk.logic.device.Compat
import mobos.kiosk.logic.payments.Payment
import mobos.kiosk.logic.payments.PaymentParser
import mobos.kiosk.logic.payments.UpiQr
import mobos.kiosk.logic.voice.Announcement
import mobos.kiosk.logic.voice.PhraseBooks
import mobos.kiosk.modes.ModeRegistry
import mobos.kiosk.payments.PaymentDb
import mobos.kiosk.payments.PaymentHub
import mobos.kiosk.logic.payments.Dedupe
import mobos.kiosk.voice.TtsEngine
import mobos.kiosk.voice.Voice
import mobos.kiosk.voice.VoicePacks
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

/**
 * SETUP PANEL (behind the PIN). Rebuilt from scratch on every change, so what you see is always
 * the current state. Sections, top to bottom:
 *   Device · Mode · Language & voice · Payments · Shop · Token · Maintenance · Security ·
 *   Remote management · Event log · Notifications seen · Danger zone
 * Every section is explained for shop owners in docs/USER_GUIDE.md.
 */
class SetupActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var col: LinearLayout
    private val fmt = SimpleDateFormat("dd MMM hh:mm a", Locale.US)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        col = column(12)
        setContentView(ScrollView(this).apply { setBackgroundColor(C.BG); addView(col) })
    }

    override fun onResume() { super.onResume(); build() }

    private fun owner() = DeviceOwner.isOwner(this)

    private fun changed() {
        Thread { Hardening.applyAll(applicationContext) }.start()
        build()
    }

    private fun build() {
        col.removeAllViews()
        col.addView(row().apply {
            addView(label("Setup", 24f, bold = true).weight(1f))
            addView(button("Close") { finish() }.apply { layoutParams = LinearLayout.LayoutParams(dp(110), LinearLayout.LayoutParams.WRAP_CONTENT) })
        })
        if (!prefs.welcomeDone) welcomeSection()
        deviceSection(); modeSection(); voiceSection(); paymentsSection(); shopSection(); tokenSection()
        maintenanceSection(); securitySection(); remoteSection(); logSection(); seenSection(); dangerSection()
    }

    private fun section(name: String, bg: Int = C.CARD): LinearLayout {
        val c = card(bg)
        c.addView(label(name, 18f, bold = true))
        col.addView(c)
        return c
    }

    private fun LinearLayout.note(text: String, color: Int = C.MUTED) = addView(label(text, 14f, color = color))

    // ---------------------------------------------------------------- Getting started
    /** First-run checklist. Disappears after "Finish setup" (everything stays reachable below). */
    private fun welcomeSection() {
        val s = section("👋 Getting started", C.WARN_BG)
        val hi = prefs.language == "hi"
        val access = PaymentHub.hasNotificationAccess(this)
        if (owner() && prefs.kioskLocked) {
            s.note("This phone is a locked kiosk. Step 0: scroll to Maintenance → Start maintenance, so the buttons below can open Android settings.", C.RED)
        }
        s.note("1. Language / भाषा", C.TEXT)
        s.addView(row().apply {
            addView(button((if (hi) "● " else "○ ") + "हिंदी") { prefs.language = "hi"; build() }.weight(1f))
            addView(button((if (!hi) "● " else "○ ") + "English") { prefs.language = "en"; build() }.weight(1f))
        })
        s.note("2. What should this phone do? (you can change it any time in Mode below)", C.TEXT)
        for (id in ModeRegistry.ids()) {
            s.addView(button((if (id == prefs.mode) "● " else "○ ") + ModeRegistry.create(id).title(prefs.language)) {
                prefs.mode = id; changed()
            })
        }
        val needsAccess = ModeRegistry.get(prefs.mode).spec.notifications
        if (needsAccess) {
            s.note("3. Notification access " + (if (access) "✅ ON" else "❌ OFF: tap the button, find Kiosk, turn it ON"), if (access) C.GREEN else C.RED)
            if (!access) {
                s.addView(button("Open notification access") { openExternal(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) })
                s.note("Android 13+: if the switch is grey, tap 'App info' below → ⋮ (top right) → Allow restricted settings, then try again.")
            }
        }
        s.note("4. Keep it running (important on Xiaomi, Oppo, Vivo, Samsung)", C.TEXT)
        s.addView(button("App info: Autostart ON, Battery = No restrictions") { openAppInfo() })
        s.addView(button("Battery optimisation list: set Kiosk to 'Don't optimise'") {
            openExternal(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        })
        s.note("5. Sound", C.TEXT)
        s.addView(button("🔊 Test sound") { Voice.applyVolume(this); Voice.say(this, Announcement.Test) })
        if (TtsEngine.languageAvailable["hi-IN"] == false)
            s.note("Hindi voice is not installed: Text-to-speech settings (Maintenance section) → Install voice data → Hindi.", C.RED)
        if (needsAccess) s.addView(button("Test payment (fake)") {
            PaymentHub.onPayment(this, Payment(50.0, "Test button", "Test"), Dedupe.Channel.APP, test = true)
        })
        s.note("Shop name / UPI ID (for the customer display) are in the Shop section below. " +
            "Later, to come back here: " + (if (owner()) "tap the title 7 times and enter your PIN." else "tap ⚙ Setup at the top right."))
        s.addView(button("✅ Finish setup") { prefs.welcomeDone = true; finish() })
    }

    private fun openAppInfo() {
        // Xiaomi has a separate Autostart screen; try it first, then the normal app info page.
        val miui = Intent().setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
        val info = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName"))
        if (owner() && prefs.kioskLocked) { openExternal(info); return }
        if (Build.MANUFACTURER.equals("Xiaomi", true) || Build.MANUFACTURER.equals("Redmi", true) || Build.MANUFACTURER.equals("POCO", true)) {
            try { startActivity(miui); return } catch (_: Exception) { }
        }
        openExternal(info)
    }

    // ---------------------------------------------------------------- Device
    private fun deviceSection() {
        val s = section("Device")
        val compat = Compat.evaluate(Build.VERSION.SDK_INT, Hardening.securityPatch(), System.currentTimeMillis())
        s.note(if (owner()) "Device Owner: YES (dedicated kiosk)" else "Device Owner: NO (normal app; set up by QR to lock the phone)",
            if (owner()) C.GREEN else C.RED)
        s.note("Device id: ${prefs.deviceId}" + (if (prefs.deviceName.isNotEmpty()) "  ·  ${prefs.deviceName}" else ""))
        s.note("App ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})  ·  Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})  ·  ${Build.MANUFACTURER} ${Build.MODEL}")
        s.note("Security patch: ${Hardening.securityPatch() ?: "unknown"}")
        for (w in compat.warnings) s.note("⚠ $w", C.RED)
        s.addView(button("Device name") { ask("Device name (e.g. Sharma Store counter)", prefs.deviceName) { prefs.deviceName = it; build() } })
    }

    // ---------------------------------------------------------------- Mode
    private fun modeSection() {
        val s = section("Mode")
        for (id in ModeRegistry.ids()) {
            val m = ModeRegistry.create(id)
            val current = id == prefs.mode
            s.addView(button((if (current) "● " else "○ ") + m.title(prefs.language)) {
                prefs.mode = id
                EventLog.add("setup", "mode -> $id")
                changed()
            })
        }
    }

    // ---------------------------------------------------------------- Voice
    private fun voiceSection() {
        val s = section("Language & voice")
        for (b in PhraseBooks.all()) {
            s.addView(button((if (prefs.language == b.code) "● " else "○ ") + b.displayName) { prefs.language = b.code; build() })
        }
        if (TtsEngine.languageAvailable["hi-IN"] == false)
            s.note("Hindi voice data is not installed. Start maintenance, then Settings > Text-to-speech > Install voice data > Hindi.", C.RED)
        val packs = VoicePacks.list(this)
        s.note("Voice: " + if (prefs.voicePack == "tts") "phone text-to-speech" else prefs.voicePack)
        s.addView(button((if (prefs.voicePack == "tts") "● " else "○ ") + "Phone text-to-speech") { prefs.voicePack = "tts"; build() })
        for (p in packs) s.addView(button((if (prefs.voicePack == p.id) "● " else "○ ") + "${p.name} (${p.language})") { prefs.voicePack = p.id; build() })
        s.addView(button("🔊 Test sound") { Voice.applyVolume(this); Voice.say(this, Announcement.Test) })
        s.addView(row().apply {
            addView(button("Volume −") { prefs.volume = (prefs.volume - 10).coerceAtLeast(10); Voice.applyVolume(this@SetupActivity); build() }.weight(1f))
            addView(label("  ${prefs.volume}%  ", 16f))
            addView(button("Volume +") { prefs.volume = (prefs.volume + 10).coerceAtMost(100); Voice.applyVolume(this@SetupActivity); build() }.weight(1f))
        })
    }

    // ---------------------------------------------------------------- Payments
    private fun paymentsSection() {
        val s = section("Payments")
        val access = PaymentHub.hasNotificationAccess(this)
        s.note(if (access) "✅ Notification access is ON" else "❌ Notification access is OFF", if (access) C.GREEN else C.RED)
        s.note("Only payment alerts from known UPI apps are read. Nothing is dismissed, tapped or sent anywhere.")
        s.addView(button("Notification access settings") { openExternal(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) })
        s.addView(button("Bank SMS backup: " + (if (prefs.smsBackup) "ON" else "OFF")) {
            prefs.smsBackup = !prefs.smsBackup
            if (prefs.smsBackup && !owner()) requestPermissions(arrayOf(android.Manifest.permission.RECEIVE_SMS), 1)
            changed()
        })
        s.addView(button("Test payment (fake, marked as test)") {
            val amt = listOf(10, 20, 50, 120, 250, 499, 1500)[Random.nextInt(7)].toDouble()
            PaymentHub.onPayment(this, Payment(amt, "Test button", "Test"), Dedupe.Channel.APP, test = true)
        })
        val installed = PaymentParser.UPI_APPS.filterKeys { packageManager.getLaunchIntentForPackage(it) != null }
        s.note("UPI apps on this phone: " + (if (installed.isEmpty()) "none" else installed.values.distinct().joinToString()))
    }

    // ---------------------------------------------------------------- Shop
    private fun shopSection() {
        val s = section("Shop")
        s.note("Name: ${prefs.shopName.ifEmpty { "—" }}")
        s.note("UPI ID: ${prefs.upiId.ifEmpty { "—" }}")
        s.addView(button("Shop name") { ask("Shop name", prefs.shopName) { prefs.shopName = it; build() } })
        s.addView(button("UPI ID (e.g. sharma@okaxis)") {
            ask("UPI ID (printed under your shop's QR sticker)", prefs.upiId) {
                val id = it.trim()
                if (id.isEmpty() || UpiQr.isValidUpiId(id)) { prefs.upiId = id; build() }
                else Toast.makeText(this, "That doesn't look like a UPI ID", Toast.LENGTH_LONG).show()
            }
        })
        s.addView(button("Show my UPI QR on the payments screen: " + (if (prefs.showQr) "ON" else "OFF")) { prefs.showQr = !prefs.showQr; build() })
        s.addView(button("Offer / notice line") { ask("Offer or notice (empty = none)", prefs.message) { prefs.message = it; build() } })
    }

    // ---------------------------------------------------------------- Token
    private fun tokenSection() {
        val s = section("Token screen")
        s.note("Current token: ${prefs.tokenNumber}  ·  Counter: ${prefs.tokenCounter.ifEmpty { "—" }}")
        s.addView(button("Reset token to 0") { prefs.tokenNumber = 0; build() })
        s.addView(button("Counter name / number") { ask("Counter (e.g. 2 or B; empty = none)", prefs.tokenCounter) { prefs.tokenCounter = it; build() } })
    }

    // ---------------------------------------------------------------- Maintenance
    private fun maintenanceSection() {
        val active = Maintenance.active(this)
        val s = section("Maintenance", if (active) C.WARN_BG else C.CARD)
        if (!owner()) {
            s.note("Not a Device Owner phone, so there is no kiosk lock. All buttons below work directly.")
        } else if (active) {
            s.note("Kiosk UNLOCKED for ${Maintenance.minutesLeft(this)} more min. It locks again by itself.")
            s.addView(button("🔒 Lock kiosk now") { Maintenance.end(this, "button"); build() })
        } else {
            s.note("Unlock for 30 minutes to install/sign in to the UPI app, change Wi-Fi, give notification access, or install Hindi voice.")
            s.addView(button("🔧 Start maintenance (30 min)") {
                Maintenance.start(this)
                try { stopLockTask() } catch (_: Exception) { }
                build()
            })
        }
        s.addView(button("Wi-Fi settings") { openExternal(Intent(Settings.ACTION_WIFI_SETTINGS)) })
        s.addView(button("Phone settings") { openExternal(Intent(Settings.ACTION_SETTINGS)) })
        s.addView(button("Text-to-speech settings") { openExternal(Intent("com.android.settings.TTS_SETTINGS")) })
        s.addView(button("Battery settings (keep app running)") { openExternal(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) })
        s.addView(button("App info (autostart, battery, restricted settings)") { openAppInfo() })
        s.addView(button("Show the Getting started steps again") { prefs.welcomeDone = false; build() })
        s.addView(button("Open Play Store") { launch("com.android.vending") })
        for ((pkg, name) in PaymentParser.UPI_APPS) {
            if (packageManager.getLaunchIntentForPackage(pkg) != null) s.addView(button("Open $name") { launch(pkg) })
        }
    }

    // ---------------------------------------------------------------- Security
    private fun securitySection() {
        val s = section("Security")
        s.addView(button("App firewall: " + (if (prefs.firewall) "ON" else "OFF")) {
            if (!prefs.firewall) confirm("Turn on the app firewall?",
                "Only this app, Google Play services (needed for payment alerts), text-to-speech and UPI apps can use the internet. Test a ₹1 payment after turning it on.") {
                prefs.firewall = true; changed()
            } else { prefs.firewall = false; changed() }
        })
        s.addView(button("Shop can change Wi-Fi without PIN: " + (if (prefs.allowWifiChange) "YES" else "NO")) {
            prefs.allowWifiChange = !prefs.allowWifiChange; changed()
        })
        s.addView(button("Change setup PIN") { PinGate.create(this) { Toast.makeText(this, "PIN changed", Toast.LENGTH_SHORT).show() } })
        if (owner()) {
            s.note("Currently enforced:", C.TEXT)
            for (line in Hardening.describe(this)) s.note("• $line")
        }
    }

    // ---------------------------------------------------------------- Remote
    private fun remoteSection() {
        val s = section("Remote management")
        if (!RemoteSync.enabled()) {
            s.note("Off: this build has no policy public key (keys/policy_public.pem). The phone works fully offline. See docs/REMOTE_MANAGEMENT.md.")
            return
        }
        s.note("Policy URL: ${prefs.policyUrl.ifEmpty { "— (none)" }}")
        s.note("Updates from: ${prefs.updateUrl.ifEmpty { BuildConfig.DEFAULT_UPDATE_URL }}")
        s.note("Last check: " + (if (prefs.lastPolicyCheck == 0L) "never" else fmt.format(Date(prefs.lastPolicyCheck))) + " · every ${prefs.pollMinutes} min")
        s.note("Result: ${prefs.lastPolicyResult}")
        s.note("Applied policy serial: ${prefs.lastPolicySerial}  ·  Heartbeat: " + (if (prefs.heartbeatUrl.isEmpty()) "off" else "on"))
        s.addView(button("Set policy URL") {
            ask("Policy URL (https://...)", prefs.policyUrl) {
                if (it.isEmpty() || it.startsWith("https://")) { prefs.policyUrl = it.trim(); build() }
                else Toast.makeText(this, "Must start with https://", Toast.LENGTH_LONG).show()
            }
        })
        s.addView(button("Check for policy and updates now") {
            Toast.makeText(this, "Checking…", Toast.LENGTH_SHORT).show()
            Thread {
                val r = RemoteSync.runIfDue(applicationContext, force = true)
                runOnUiThread { Toast.makeText(this, r, Toast.LENGTH_LONG).show(); build() }
            }.start()
        })
        s.addView(button("Run watchdog now") { Thread { WatchdogJob.runOnce(applicationContext); runOnUiThread { build() } }.start() })
    }

    // ---------------------------------------------------------------- Logs
    private fun logSection() {
        val s = section("Event log (newest first)")
        val lines = EventLog.read().take(60)
        s.addView(label(if (lines.isEmpty()) "Empty" else lines.joinToString("\n"), 11f, color = C.MUTED).apply { setTextIsSelectable(true) })
    }

    private fun seenSection() {
        val s = section("Notifications / SMS seen (✔ = announced)")
        val seen = PaymentDb.get(this).seen()
        if (seen.isEmpty()) s.note("Nothing seen yet")
        val t = StringBuilder()
        for (x in seen) {
            t.append(if (x.ok) "✔ " else "✘ ").append(fmt.format(Date(x.t))).append("  ").append(x.pkg).append('\n')
            t.append("   ").append(x.title).append(" | ").append(x.body).append("\n\n")
        }
        s.addView(label(t.toString(), 11f, color = C.MUTED).apply { setTextIsSelectable(true) })
        s.note("If a real payment shows ✘, copy its text into logic/src/test/.../PaymentParserTest.kt and fix the parser (docs/RUNBOOK.md).")
    }

    // ---------------------------------------------------------------- Danger
    private fun dangerSection() {
        val s = section("Danger zone", C.DANGER_BG)
        s.addView(button("Clear payment history") {
            confirm("Delete all payment history?", "This can't be undone.") { PaymentHub.clearAll(this); build() }
        })
        if (owner()) s.addView(button("Remove Device Owner (give phone back to normal)") {
            confirm("Remove Device Owner?", "All locks are removed and the app becomes a normal app. To make it a kiosk again you must factory reset and scan the QR.") {
                OwnerRemoval.remove(this); build()
            }
        })
    }

    // ---------------------------------------------------------------- helpers
    /** Other apps/Settings can only open while the kiosk is unlocked (maintenance) on owner phones. */
    private fun openExternal(intent: Intent) {
        if (owner() && prefs.kioskLocked) {
            Toast.makeText(this, "Start maintenance first (Maintenance section)", Toast.LENGTH_LONG).show()
            return
        }
        try { startActivity(intent) } catch (_: Exception) {
            try { startActivity(Intent(Settings.ACTION_SETTINGS)) } catch (_: Exception) { }
        }
    }

    private fun launch(pkg: String) { packageManager.getLaunchIntentForPackage(pkg)?.let { openExternal(it) } }

    private fun ask(title: String, current: String, onOk: (String) -> Unit) {
        val f = EditText(this).apply { setText(current); inputType = InputType.TYPE_CLASS_TEXT; setSingleLine() }
        AlertDialog.Builder(this).setTitle(title).setView(f)
            .setPositiveButton("Save") { _, _ -> onOk(f.text.toString().trim()) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun confirm(title: String, msg: String, onYes: () -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setMessage(msg)
            .setPositiveButton("Yes") { _, _ -> onYes() }
            .setNegativeButton("Cancel", null).show()
    }

}
