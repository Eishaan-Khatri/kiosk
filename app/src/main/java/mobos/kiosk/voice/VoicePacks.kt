package mobos.kiosk.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import mobos.kiosk.core.EventLog
import mobos.kiosk.core.Net
import mobos.kiosk.logic.voice.Utterance
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipInputStream

/**
 * Recorded voice packs: a regional language, a hired voice artist, or the shop owner's own voice.
 *
 * A pack is a zip with:
 *   manifest.json   {"id":"papa-hi","name":"Papa (Hindi)","language":"hi","format":"m4a"}
 *   chime.m4a, rupees.m4a, received.m4a, n_0.m4a ... n_99.m4a, hundred.m4a, ...
 * Full list of clip names: logic/.../voice/Voice.kt IndianNumbers.allClipKeys(), and docs/VOICE.md.
 * tools/voicepack_check.py checks a folder before you zip it.
 *
 * Installed to filesDir/voicepacks/<id>/. Pushed to phones with the remote policy
 * (voicePackUrl + voicePackSha256), then selected with voicePack = "<id>".
 * If a pack lacks any clip an announcement needs, that announcement uses text-to-speech instead.
 */
class VoicePack(val id: String, val name: String, val language: String, private val dir: File, private val format: String) : VoiceEngine {

    fun clip(key: String) = File(dir, "$key.$format")
    fun hasAll(keys: List<String>) = keys.all { clip(it).isFile }

    override fun speak(ctx: Context, u: Utterance, done: () -> Unit) {
        val files = u.clipKeys()?.map { clip(it) } ?: run { done(); return }
        playChain(files, 0, done)
    }

    private fun playChain(files: List<File>, i: Int, done: () -> Unit) {
        if (i >= files.size) { done(); return }
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            mp.setDataSource(files[i].absolutePath)
            mp.setOnCompletionListener { it.release(); playChain(files, i + 1, done) }
            mp.setOnErrorListener { p, _, _ -> p.release(); playChain(files, i + 1, done); true }
            mp.prepare()
            mp.start()
        } catch (e: Exception) {
            EventLog.error("voice", "clip ${files[i].name}", e)
            mp.release()
            playChain(files, i + 1, done)
        }
    }
}

object VoicePacks {
    private const val MAX_ZIP = 50L * 1024 * 1024

    private fun root(ctx: Context) = File(ctx.filesDir, "voicepacks").apply { mkdirs() }

    fun list(ctx: Context): List<VoicePack> =
        root(ctx).listFiles()?.filter { it.isDirectory }?.mapNotNull { load(it) } ?: emptyList()

    fun get(ctx: Context, id: String): VoicePack? = load(File(root(ctx), id))

    private fun load(dir: File): VoicePack? = try {
        val m = JSONObject(File(dir, "manifest.json").readText())
        VoicePack(m.getString("id"), m.optString("name", m.getString("id")), m.optString("language", "hi"),
            dir, m.optString("format", "m4a"))
    } catch (_: Exception) { null }

    /** Download, check SHA-256, unzip. Call from a background thread. */
    fun installFromUrl(ctx: Context, url: String, sha256: String): Boolean {
        val zip = File(ctx.cacheDir, "voicepack.zip")
        return try {
            val got = Net.download(url, zip, MAX_ZIP)
            if (!got.equals(sha256, true)) { EventLog.add("voice", "pack rejected: checksum mismatch"); false }
            else installZip(ctx, zip)
        } catch (e: Exception) {
            EventLog.error("voice", "pack download failed", e); false
        } finally { zip.delete() }
    }

    fun installZip(ctx: Context, zip: File): Boolean {
        val tmp = File(root(ctx), ".incoming").apply { deleteRecursively(); mkdirs() }
        ZipInputStream(zip.inputStream()).use { zin ->
            var total = 0L
            while (true) {
                val e = zin.nextEntry ?: break
                if (e.isDirectory) continue
                // Flatten folders and refuse "../" tricks: only plain file names are used.
                val name = e.name.substringAfterLast('/')
                if (name.isEmpty() || name.startsWith(".") || !name.matches(Regex("[A-Za-z0-9_.-]{1,64}"))) continue
                File(tmp, name).outputStream().use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = zin.read(buf); if (n < 0) break
                        total += n
                        if (total > MAX_ZIP * 3) throw RuntimeException("pack too big")
                        out.write(buf, 0, n)
                    }
                }
            }
        }
        val pack = load(tmp) ?: run { EventLog.add("voice", "pack has no valid manifest.json"); tmp.deleteRecursively(); return false }
        if (!pack.id.matches(Regex("[a-z0-9_-]{1,40}"))) { tmp.deleteRecursively(); return false }
        val dest = File(root(ctx), pack.id)
        dest.deleteRecursively()
        tmp.renameTo(dest)
        EventLog.add("voice", "installed pack ${pack.id}")
        return true
    }
}
