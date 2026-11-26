package mobos.kiosk.voice

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import mobos.kiosk.core.EventLog
import mobos.kiosk.core.Prefs
import mobos.kiosk.logic.voice.Announcement
import mobos.kiosk.logic.voice.PhraseBooks
import mobos.kiosk.logic.voice.Utterance

/**
 * Speaks announcements. One queue, so two payments arriving together are spoken one after the
 * other, never on top of each other.
 *
 *   Voice.say(ctx, Announcement.PaymentReceived(250.0))
 *     -> PhraseBook for the chosen language builds an Utterance (logic/.../voice/Voice.kt)
 *     -> engine: a recorded voice pack if one is selected AND has every clip needed,
 *                otherwise the phone's text-to-speech
 *
 * To add a new kind of voice (e.g. a cloud voice), implement [VoiceEngine] and pick it in [engineFor].
 */
object Voice {
    private val main = Handler(Looper.getMainLooper())
    private val queue = ArrayDeque<Utterance>()
    private var busy = false
    private lateinit var app: Context

    fun init(ctx: Context) {
        app = ctx.applicationContext
        TtsEngine.init(app)
    }

    fun say(ctx: Context, a: Announcement) {
        if (!::app.isInitialized) init(ctx)
        val book = PhraseBooks.get(Prefs(ctx).language)
        val u = book.build(a)
        main.post {
            queue.addLast(u)
            if (!busy) next()
        }
    }

    private fun next() {
        val u = queue.removeFirstOrNull() ?: run { busy = false; return }
        busy = true
        val engine = engineFor(u)
        // Safety net: if an engine never reports "done", move on after 15 s.
        var finished = false
        val done = { if (!finished) { finished = true; main.post { next() } } }
        main.postDelayed({ done() }, 15_000)
        try {
            engine.speak(app, u, done)
        } catch (e: Throwable) {
            EventLog.error("voice", "engine failed", e)
            done()
        }
    }

    private fun engineFor(u: Utterance): VoiceEngine {
        val packId = Prefs(app).voicePack
        if (packId != "tts") {
            val pack = VoicePacks.get(app, packId)
            val keys = u.clipKeys()
            if (pack != null && pack.language == Prefs(app).language && keys != null && pack.hasAll(keys)) return pack
        }
        return TtsEngine
    }

    /** Set media volume to the configured level (called when the kiosk screen starts). */
    fun applyVolume(ctx: Context) {
        val v = Prefs(ctx).volume
        if (v < 0) return
        try {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, (max * v / 100).coerceIn(1, max), 0)
        } catch (_: Exception) { }
    }
}

/** Something that can play an [Utterance]. Must call [done] exactly once when finished. */
interface VoiceEngine {
    fun speak(ctx: Context, u: Utterance, done: () -> Unit)
}
