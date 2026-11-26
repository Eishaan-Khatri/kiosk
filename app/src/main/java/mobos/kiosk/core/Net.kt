package mobos.kiosk.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

/**
 * Outbound HTTPS only. The phone never opens a port or accepts connections; it only fetches
 * (policy, update, voice pack) and posts (heartbeat). Plain http:// is refused here AND by the
 * manifest (usesCleartextTraffic=false).
 */
object Net {
    private const val TIMEOUT = 20_000

    private fun open(url: String): HttpsURLConnection {
        require(url.startsWith("https://")) { "https only" }
        val c = URL(url).openConnection() as HttpsURLConnection
        c.connectTimeout = TIMEOUT
        c.readTimeout = TIMEOUT
        c.instanceFollowRedirects = true // GitHub release downloads redirect (https -> https only)
        c.setRequestProperty("User-Agent", "Kiosk-Android")
        return c
    }

    /** GET a small text file (max [maxBytes]). */
    fun getText(url: String, maxBytes: Int = 256 * 1024): String {
        val c = open(url)
        try {
            val code = c.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw RuntimeException("HTTP $code")
            c.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > maxBytes) throw RuntimeException("file too big")
                }
                return out.toString("UTF-8")
            }
        } finally { c.disconnect() }
    }

    /** Download to [dest], return the SHA-256 (hex) of what was written. */
    fun download(url: String, dest: File, maxBytes: Long = 200L * 1024 * 1024): String {
        val c = open(url)
        try {
            val code = c.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw RuntimeException("HTTP $code")
            val md = MessageDigest.getInstance("SHA-256")
            var total = 0L
            c.inputStream.use { input ->
                FileOutputStream(dest).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        total += n
                        if (total > maxBytes) throw RuntimeException("download too big")
                        md.update(buf, 0, n); out.write(buf, 0, n)
                    }
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        } finally { c.disconnect() }
    }

    /** POST JSON. Returns the HTTP status code. */
    fun postJson(url: String, json: String, headers: Map<String, String>): Int {
        val c = open(url)
        try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            for ((k, v) in headers) c.setRequestProperty(k, v)
            c.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            return c.responseCode
        } finally { c.disconnect() }
    }
}
