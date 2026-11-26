package mobos.kiosk.core

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A small on-phone diary of what the app did ("policy applied", "update failed: ...",
 * "battery 47°C"). Shown in the setup panel under "Event log". This is the FIRST place to look
 * when something goes wrong (see docs/RUNBOOK.md).
 *
 * Kept to the last ~300 lines in filesDir/events.log. Never write SMS bodies, PINs or keys here.
 */
object EventLog {
    private const val MAX_LINES = 300
    private var file: File? = null
    private val fmt = SimpleDateFormat("dd MMM HH:mm:ss", Locale.US)

    fun init(ctx: Context) { file = File(ctx.filesDir, "events.log") }

    @Synchronized
    fun add(tag: String, msg: String) {
        Log.i("Kiosk/$tag", msg)
        val f = file ?: return
        try {
            val line = "${fmt.format(Date())}  [$tag] ${msg.replace('\n', ' ').take(300)}"
            val lines = if (f.exists()) f.readLines() else emptyList()
            f.writeText((lines.takeLast(MAX_LINES - 1) + line).joinToString("\n") + "\n")
        } catch (_: Exception) { }
    }

    fun error(tag: String, msg: String, e: Throwable?) =
        add(tag, "$msg: ${e?.javaClass?.simpleName} ${e?.message ?: ""}")

    /** Newest first. */
    @Synchronized
    fun read(): List<String> = try { file?.takeIf { it.exists() }?.readLines()?.reversed() ?: emptyList() } catch (_: Exception) { emptyList() }

    @Synchronized
    fun clear() { try { file?.delete() } catch (_: Exception) { } }
}
