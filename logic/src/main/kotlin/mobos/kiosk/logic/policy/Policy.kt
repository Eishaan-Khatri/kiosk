package mobos.kiosk.logic.policy

import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

/**
 * The remote policy: settings the owner pushes to phones, an optional app update, and commands.
 *
 * File on the web (any HTTPS host: GitHub release, Supabase Storage, your own site):
 *
 *   { "payload": "<base64 of the policy JSON>", "sig": "<base64 ECDSA signature of those bytes>" }
 *
 * Policy JSON (all fields optional except serial). See docs/REMOTE_MANAGEMENT.md for every field.
 *
 *   {
 *     "serial": 7,                         // must go up every time; old files are ignored (no replay)
 *     "expires": "2027-01-31T00:00:00Z",   // optional
 *     "devices": ["*"],                    // "*" or a list of device ids from the setup panel
 *     "settings": { "mode": "payments", "language": "hi", ... },
 *     "update": { "versionCode": 12, "url": "https://.../kiosk.apk", "sha256": "<hex>" },
 *     "commands": [ { "id": "c-001", "type": "lock", "devices": ["ab12cd34"] } ]
 *   }
 *
 * Unknown fields are ignored, so old phones keep working with newer policy files.
 */
data class Policy(
    val serial: Long,
    val expiresMillis: Long?,
    val devices: List<String>,
    val settings: PolicySettings,
    val update: UpdateInfo?,
    val commands: List<Command>,
) {
    fun targets(deviceId: String) = devices.isEmpty() || "*" in devices || deviceId in devices
}

/** Every value is nullable: null means "leave the phone's current value alone". */
data class PolicySettings(
    val mode: String? = null,
    val language: String? = null,
    val voicePack: String? = null,
    val kiosk: Boolean? = null,
    val smsBackup: Boolean? = null,
    val firewall: Boolean? = null,
    val firewallAllow: List<String>? = null,
    val extraPaymentApps: List<String>? = null,
    val heartbeatUrl: String? = null,
    val heartbeatKey: String? = null,
    val pollMinutes: Int? = null,
    val setupPinHash: String? = null,
    val shopName: String? = null,
    val upiId: String? = null,
    val showQr: Boolean? = null,
    val tokenCounter: String? = null,
    val volume: Int? = null,
    val allowWifiChange: Boolean? = null,
    val updateWindowStart: Int? = null,
    val updateWindowEnd: Int? = null,
    val message: String? = null,
    /** Zip of a recorded voice pack (see docs/VOICE.md) and its SHA-256 (hex). */
    val voicePackUrl: String? = null,
    val voicePackSha256: String? = null,
    /** Move phones to a new policy address (e.g. when you change hosting). */
    val policyUrl: String? = null,
)

data class UpdateInfo(val versionCode: Int, val url: String, val sha256: String)

data class Command(val id: String, val type: String, val devices: List<String>, val arg: String?) {
    fun targets(deviceId: String) = "*" in devices || deviceId in devices

    companion object {
        /** Commands the phone understands. Anything else is ignored and logged. */
        val KNOWN = setOf("lock", "unlock", "wipe", "reboot", "maintenance", "message", "clear_history", "remove_owner")
    }
}

class PolicyException(msg: String) : Exception(msg)

object PolicyParser {

    /** Checks the signature, then parses. Throws [PolicyException] on any problem. */
    fun parseSigned(envelopeJson: String, verifier: SignatureVerifier): Policy {
        val env = try { JSONObject(envelopeJson) } catch (e: Exception) { throw PolicyException("not JSON") }
        val payloadB64 = env.optString("payload", "")
        val sig = env.optString("sig", "")
        if (payloadB64.isEmpty() || sig.isEmpty()) throw PolicyException("missing payload or sig")
        val bytes = try { Base64.getDecoder().decode(payloadB64) } catch (e: Exception) { throw PolicyException("bad base64") }
        if (!verifier.verify(bytes, sig)) throw PolicyException("bad signature")
        return parse(String(bytes, Charsets.UTF_8))
    }

    fun parse(json: String): Policy {
        val o = try { JSONObject(json) } catch (e: Exception) { throw PolicyException("payload not JSON") }
        if (!o.has("serial")) throw PolicyException("no serial")
        val s = o.optJSONObject("settings") ?: JSONObject()
        val u = o.optJSONObject("update")
        return Policy(
            serial = o.optLong("serial", -1).also { if (it < 0) throw PolicyException("bad serial") },
            expiresMillis = o.optString("expires", "").takeIf { it.isNotEmpty() }?.let(::parseIsoUtc),
            devices = strings(o.optJSONArray("devices")),
            settings = PolicySettings(
                mode = s.str("mode"),
                language = s.str("language"),
                voicePack = s.str("voicePack"),
                kiosk = s.bool("kiosk"),
                smsBackup = s.bool("smsBackup"),
                firewall = s.bool("firewall"),
                firewallAllow = if (s.has("firewallAllow")) strings(s.optJSONArray("firewallAllow")) else null,
                extraPaymentApps = if (s.has("extraPaymentApps")) strings(s.optJSONArray("extraPaymentApps")) else null,
                heartbeatUrl = s.str("heartbeatUrl")?.also { requireHttps(it) },
                heartbeatKey = s.str("heartbeatKey"),
                pollMinutes = s.int("pollMinutes")?.coerceIn(15, 24 * 60),
                setupPinHash = s.str("setupPinHash"),
                shopName = s.str("shopName"),
                upiId = s.str("upiId"),
                showQr = s.bool("showQr"),
                tokenCounter = s.str("tokenCounter"),
                volume = s.int("volume")?.coerceIn(0, 100),
                allowWifiChange = s.bool("allowWifiChange"),
                updateWindowStart = s.int("updateWindowStart")?.coerceIn(0, 1439),
                updateWindowEnd = s.int("updateWindowEnd")?.coerceIn(0, 1439),
                message = s.str("message"),
                voicePackUrl = s.str("voicePackUrl")?.also { requireHttps(it) },
                voicePackSha256 = s.str("voicePackSha256")?.lowercase(),
                policyUrl = s.str("policyUrl")?.also { requireHttps(it) },
            ),
            update = u?.let {
                val url = it.optString("url", "")
                val sha = it.optString("sha256", "").lowercase()
                val vc = it.optInt("versionCode", 0)
                if (url.isEmpty() || vc <= 0 || !sha.matches(Regex("[0-9a-f]{64}"))) throw PolicyException("bad update block")
                requireHttps(url)
                UpdateInfo(vc, url, sha)
            },
            commands = parseCommands(o.optJSONArray("commands")),
        )
    }

    private fun parseCommands(a: JSONArray?): List<Command> {
        if (a == null) return emptyList()
        val out = ArrayList<Command>()
        for (i in 0 until a.length()) {
            val c = a.optJSONObject(i) ?: continue
            val id = c.optString("id", "")
            val type = c.optString("type", "")
            if (id.isEmpty() || type.isEmpty()) continue
            val devices = strings(c.optJSONArray("devices"))
            // A command with no device list would hit every phone. Wipe must always name devices.
            if (devices.isEmpty()) continue
            if (type == "wipe" && "*" in devices) continue
            out.add(Command(id, type, devices, c.optString("arg", "").ifEmpty { null }))
        }
        return out
    }

    private fun requireHttps(url: String) {
        if (!url.startsWith("https://")) throw PolicyException("only https:// URLs are allowed: $url")
    }

    private fun strings(a: JSONArray?): List<String> {
        if (a == null) return emptyList()
        return (0 until a.length()).mapNotNull { a.optString(it, "").takeIf { s -> s.isNotEmpty() } }
    }

    private fun JSONObject.str(k: String): String? = if (has(k) && !isNull(k)) optString(k, "") else null
    private fun JSONObject.bool(k: String): Boolean? = if (has(k) && !isNull(k)) optBoolean(k) else null
    private fun JSONObject.int(k: String): Int? = if (has(k) && !isNull(k)) optInt(k) else null

    /** "2027-01-31T00:00:00Z" -> millis. Only the plain UTC form, to stay simple on Android 7. */
    fun parseIsoUtc(s: String): Long {
        val m = Regex("""(\d{4})-(\d{2})-(\d{2})(?:T(\d{2}):(\d{2})(?::(\d{2}))?Z?)?""").matchEntire(s.trim())
            ?: throw PolicyException("bad date $s")
        val g = m.groupValues
        val c = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        c.clear()
        c.set(g[1].toInt(), g[2].toInt() - 1, g[3].toInt(),
            g[4].ifEmpty { "0" }.toInt(), g[5].ifEmpty { "0" }.toInt(), g[6].ifEmpty { "0" }.toInt())
        return c.timeInMillis
    }
}

/** Decides whether a verified policy should be applied on this phone. */
object PolicyGate {
    sealed class Result {
        object Apply : Result()
        data class Skip(val reason: String) : Result()
    }

    fun check(p: Policy, lastAppliedSerial: Long, deviceId: String, nowMillis: Long): Result = when {
        p.serial <= lastAppliedSerial -> Result.Skip("serial ${p.serial} is not newer than $lastAppliedSerial")
        p.expiresMillis != null && nowMillis > p.expiresMillis -> Result.Skip("policy expired")
        !p.targets(deviceId) -> Result.Skip("not for this device")
        else -> Result.Apply
    }

    /** Commands to run now: aimed at this phone, known, and not run before. */
    fun pendingCommands(p: Policy, deviceId: String, alreadyRun: Set<String>): List<Command> =
        p.commands.filter { it.targets(deviceId) && it.type in Command.KNOWN && it.id !in alreadyRun }
}
