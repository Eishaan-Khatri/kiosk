package mobos.kiosk.ui

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import mobos.kiosk.core.DeviceOwner
import mobos.kiosk.core.EventLog
import mobos.kiosk.core.Hardening
import mobos.kiosk.core.Maintenance
import mobos.kiosk.core.Prefs
import mobos.kiosk.core.UiBus
import mobos.kiosk.logic.payments.PaymentRecord
import mobos.kiosk.modes.Mode
import mobos.kiosk.modes.ModeRegistry
import mobos.kiosk.payments.PaymentHub
import mobos.kiosk.voice.Voice

/**
 * THE KIOSK SCREEN. On Device Owner phones this is the HOME screen and is pinned (lock task),
 * so it's the only thing the phone shows.
 *
 * Layout:  [title bar]  [warning banners]  [current mode's screen]   (+ full-screen "locked" cover)
 *
 * Hidden door: tap the title 7 times -> PIN -> setup panel.
 */
class HostActivity : Activity() {

    companion object {
        /** Auto-open setup at most once per app start, even if the user backs out. */
        private var welcomeShownThisRun = false
    }

    private lateinit var prefs: Prefs
    private lateinit var title: TextView
    private lateinit var gear: TextView
    private lateinit var banner: TextView
    private lateinit var container: FrameLayout
    private lateinit var lockCover: LinearLayout
    private var mode: Mode? = null
    private var modeId = ""
    private var language = ""
    private var lockedState: Boolean? = null
    private var taps = 0
    private var lastTap = 0L
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() { refresh(); handler.postDelayed(this, 3000) }
    }
    private val onChange: () -> Unit = { refresh() }
    private val onPayment: (PaymentRecord) -> Unit = { mode?.onPayment(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else { @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED) }

        val root = FrameLayout(this).apply { setBackgroundColor(C.BG) }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val top = row().apply { setPadding(dp(16), dp(12), dp(8), dp(8)) }
        title = label("Kiosk", 20f, bold = true).apply { setOnClickListener { titleTapped() } }
        top.addView(title.weight(1f))
        // Visible settings button whenever the phone is NOT a locked kiosk (normal install, or maintenance).
        gear = label("⚙ Setup", 17f, bold = true, color = C.GREEN).apply {
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setOnClickListener { openSetup() }
        }
        top.addView(gear)
        col.addView(top)
        banner = label("", 14f).apply {
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setBackgroundColor(C.WARN_BG)
            visible(false)
        }
        col.addView(banner)
        container = FrameLayout(this)
        col.addView(container, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(col)

        lockCover = column(32).apply {
            gravity = Gravity.CENTER
            setBackgroundColor(C.DANGER_BG)
            isClickable = true
            visible(false)
            addView(label("🔒", 64f).apply { gravity = Gravity.CENTER })
            addView(label("This device is locked by its owner.\nयह डिवाइस मालिक द्वारा लॉक है।", 20f, bold = true).apply { gravity = Gravity.CENTER })
            addView(button("Owner unlock (PIN)") {
                PinGate.ask(this@HostActivity) { prefs.remoteLocked = false; EventLog.add("remote", "unlocked with PIN"); refresh() }
            })
        }
        root.addView(lockCover, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        setContentView(root)

        Thread { Hardening.applyAll(applicationContext) }.start()
        Voice.applyVolume(this)
    }

    override fun onResume() {
        super.onResume()
        Maintenance.endIfExpired(this)
        applyLockTask()
        showModeIfChanged()
        if (!prefs.welcomeDone && !welcomeShownThisRun) {
            // First launch: open setup with the "Getting started" steps (PIN creation first on kiosk phones).
            welcomeShownThisRun = true
            openSetup()
        }
        UiBus.subscribe(onChange)
        PaymentHub.addListener(onPayment)
        PaymentHub.rebindListener(this)
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
        UiBus.unsubscribe(onChange)
        PaymentHub.removeListener(onPayment)
    }

    override fun onDestroy() { mode?.onHide(); super.onDestroy() }

    /** Back does nothing on the kiosk screen. */
    @Deprecated("Deprecated in Android") override fun onBackPressed() {}

    private fun applyLockTask() {
        lockedState = prefs.kioskLocked
        if (!DeviceOwner.isOwner(this)) return
        try {
            if (prefs.kioskLocked) {
                if (DeviceOwner.dpm(this).isLockTaskPermitted(packageName)) startLockTask()
            } else {
                stopLockTask()
            }
        } catch (e: Exception) { EventLog.error("kiosk", "lock task", e) }
    }

    private fun showModeIfChanged() {
        if (prefs.mode == modeId && prefs.language == language && mode != null) { refresh(); return }
        mode?.onHide()
        modeId = prefs.mode
        language = prefs.language
        val m = ModeRegistry.create(modeId)
        mode = m
        container.removeAllViews()
        container.addView(m.createView(this))
        title.text = m.title(language)
        refresh()
    }

    private fun refresh() {
        if (prefs.mode != modeId || prefs.language != language) { showModeIfChanged(); return }
        if (lockedState != prefs.kioskLocked) applyLockTask() // maintenance started/ended (e.g. remotely)
        lockCover.visible(prefs.remoteLocked)
        gear.visible(!lockedKiosk())
        val warnings = ArrayList<String>()
        if (Maintenance.active(this) && DeviceOwner.isOwner(this))
            warnings.add("🔧 Maintenance: kiosk unlocked for ${Maintenance.minutesLeft(this)} more min")
        if (prefs.batteryAlert.isNotEmpty()) warnings.add("🔥 " + prefs.batteryAlert)
        if (prefs.message.isNotEmpty() && modeId != "customer_display") warnings.add("📢 " + prefs.message)
        banner.text = warnings.joinToString("\n")
        banner.visible(warnings.isNotEmpty())
        try { mode?.refresh() } catch (e: Exception) { EventLog.error("ui", "mode refresh", e) }
    }

    /** True only on a Device Owner phone whose kiosk is locked: then setup needs 7 taps + PIN. */
    private fun lockedKiosk() = DeviceOwner.isOwner(this) && prefs.kioskLocked

    /** Opens the setup panel. PIN only on a locked kiosk; a normal install opens it straight away. */
    fun openSetup() {
        val go = { startActivity(Intent(this, SetupActivity::class.java)) }
        if (lockedKiosk()) PinGate.ask(this, go) else go()
    }

    /** Red "notification access is off" line was tapped. */
    fun openNotificationAccess() {
        if (lockedKiosk()) { openSetup(); return }
        try { startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) }
        catch (_: Exception) { try { startActivity(Intent(Settings.ACTION_SETTINGS)) } catch (_: Exception) { } }
    }

    private fun titleTapped() {
        val now = System.currentTimeMillis()
        taps = if (now - lastTap < 1500) taps + 1 else 1
        lastTap = now
        if (taps >= 7) {
            taps = 0
            PinGate.ask(this) { startActivity(Intent(this, SetupActivity::class.java)) }
        }
    }
}
