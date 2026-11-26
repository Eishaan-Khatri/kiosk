package mobos.kiosk.modes

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import mobos.kiosk.core.Prefs
import mobos.kiosk.logic.device.ModeIds
import mobos.kiosk.logic.device.ModeSpec
import mobos.kiosk.logic.voice.Announcement
import mobos.kiosk.ui.C
import mobos.kiosk.ui.HostActivity
import mobos.kiosk.ui.button
import mobos.kiosk.ui.column
import mobos.kiosk.ui.dp
import mobos.kiosk.ui.label
import mobos.kiosk.ui.row
import mobos.kiosk.ui.weight
import mobos.kiosk.voice.Voice

/**
 * TOKEN / QUEUE MODE ("token"): for clinics, salons, bakeries, RTO agents.
 * Huge "now serving" number. Next = +1 and announce ("Token number 12, counter 2").
 * Repeat = say it again. Back = -1 (silent). Reset is in the setup panel.
 * Needs no camera, mic, SMS or notifications, so all of those are switched off.
 */
class TokenMode : Mode {
    override val spec = ModeSpec(ModeIds.TOKEN)
    override fun title(language: String) = if (language == "hi") "टोकन स्क्रीन" else "Token / queue screen"

    private lateinit var host: HostActivity
    private lateinit var heading: TextView
    private lateinit var number: TextView
    private lateinit var counter: TextView

    override fun createView(host: HostActivity): View {
        this.host = host
        val col = host.column(20).apply { gravity = Gravity.CENTER_HORIZONTAL }
        heading = host.label("", 26f, color = C.MUTED).apply { gravity = Gravity.CENTER }
        col.addView(heading)
        number = host.label("0", 150f, bold = true).apply { gravity = Gravity.CENTER }
        col.addView(number)
        counter = host.label("", 24f, color = C.MUTED).apply { gravity = Gravity.CENTER }
        col.addView(counter)

        val hi = Prefs(host).language == "hi"
        col.addView(host.button(if (hi) "अगला  ▶" else "Next  ▶") { change(+1, speak = true) }.apply {
            textSize = 30f; minHeight = host.dp(110)
        })
        val r = host.row()
        r.addView(host.button(if (hi) "◀  पिछला" else "◀  Back") { change(-1, speak = false) }.weight(1f))
        r.addView(host.button(if (hi) "🔊 दोबारा" else "🔊 Repeat") { announce() }.weight(1f))
        col.addView(r, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        return col
    }

    private fun change(delta: Int, speak: Boolean) {
        val p = Prefs(host)
        p.tokenNumber = (p.tokenNumber + delta).coerceIn(0, 9999)
        refresh()
        if (speak) announce()
    }

    private fun announce() {
        val p = Prefs(host)
        if (p.tokenNumber > 0) Voice.say(host, Announcement.Token(p.tokenNumber, p.tokenCounter.ifEmpty { null }))
    }

    override fun refresh() {
        val p = Prefs(host)
        val hi = p.language == "hi"
        heading.text = if (hi) "अभी नंबर" else "Now serving"
        number.text = p.tokenNumber.toString()
        counter.text = if (p.tokenCounter.isEmpty()) "" else (if (hi) "काउंटर " else "Counter ") + p.tokenCounter
    }
}
