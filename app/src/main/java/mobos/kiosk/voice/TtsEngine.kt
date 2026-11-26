package mobos.kiosk.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import mobos.kiosk.core.EventLog
import mobos.kiosk.logic.voice.Utterance
import mobos.kiosk.logic.voice.VoiceToken
import java.util.Locale

/**
 * The phone's built-in text-to-speech (usually "Speech Services by Google").
 * Hindi needs the Hindi voice data installed: Settings > Text-to-speech > Install voice data.
 * If the language isn't available, it speaks the English phrase instead.
 */
object TtsEngine : VoiceEngine {
    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    private val waiting = ArrayList<() -> Unit>()
    private val callbacks = HashMap<String, () -> Unit>()

    /** null = not known yet. Shown in the setup panel. */
    var languageAvailable = HashMap<String, Boolean>()
        private set

    @Synchronized
    fun init(ctx: Context) {
        if (tts != null) return
        tts = TextToSpeech(ctx.applicationContext) { status -> main.post { onReady(status) } }
    }

    private fun onReady(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            EventLog.add("voice", "text-to-speech not available (status $status)")
            try { engine.shutdown() } catch (_: Exception) { }
            tts = null; ready = false
            waiting.toList().forEach { it() }; waiting.clear()
            return
        }
        engine.setAudioAttributes(AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) {}
            override fun onDone(id: String) { finish(id) }
            @Deprecated("old API") override fun onError(id: String) { finish(id) }
        })
        for (code in listOf("hi-IN", "en-IN")) {
            languageAvailable[code] = engine.isLanguageAvailable(Locale.forLanguageTag(code)) >= TextToSpeech.LANG_AVAILABLE
        }
        ready = true
        waiting.toList().forEach { it() }; waiting.clear()
    }

    private fun finish(id: String) {
        val cb = synchronized(callbacks) { callbacks.remove(id) } ?: return
        main.post(cb)
    }

    override fun speak(ctx: Context, u: Utterance, done: () -> Unit) {
        init(ctx)
        if (!ready) {
            if (tts == null) { init(ctx) }
            waiting.add { speakNow(ctx, u, done) }
            return
        }
        speakNow(ctx, u, done)
    }

    private fun speakNow(ctx: Context, u: Utterance, done: () -> Unit) {
        val engine = tts
        val withChime = u.tokens.firstOrNull() is VoiceToken.Chime
        if (withChime) chime()
        if (engine == null || !ready) { done(); return }
        main.postDelayed({
            val loc = Locale.forLanguageTag(u.locale)
            val ok = engine.isLanguageAvailable(loc) >= TextToSpeech.LANG_AVAILABLE
            val text = if (ok) u.text else englishFallback(u)
            engine.setLanguage(if (ok) loc else Locale("en", "IN"))
            val id = "u" + System.nanoTime()
            synchronized(callbacks) { callbacks[id] = done }
            if (engine.speak(text, TextToSpeech.QUEUE_ADD, null, id) != TextToSpeech.SUCCESS) finish(id)
        }, if (withChime) 400L else 0L)
    }

    /** If e.g. Hindi voice data is missing, still say something useful. */
    private fun englishFallback(u: Utterance): String {
        val numbers = u.tokens.filterIsInstance<VoiceToken.Number>().map { it.value }
        return if (u.tokens.any { it is VoiceToken.Clip && it.key == "rupees" } && numbers.isNotEmpty()) {
            if (numbers.size >= 2) "Received ${numbers[0]} rupees and ${numbers[1]} paise" else "Received ${numbers[0]} rupees"
        } else if (u.tokens.any { it is VoiceToken.Clip && it.key == "token_number" } && numbers.isNotEmpty()) {
            "Token number ${numbers[0]}"
        } else u.text
    }

    fun chime() {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 100)
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 300)
            main.postDelayed({ tg.release() }, 500)
        } catch (_: RuntimeException) {
            // Some old phones refuse ToneGenerator; the voice still plays.
        }
    }
}
