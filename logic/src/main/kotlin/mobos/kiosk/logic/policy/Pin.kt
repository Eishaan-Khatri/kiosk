package mobos.kiosk.logic.policy

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Setup-panel PIN. Only a salted, slow hash is stored, never the PIN itself.
 * Format: "pbkdf2:<iterations>:<salt base64>:<hash base64>"
 * PBKDF2-HMAC-SHA1 is used because it exists on Android 7 (the SHA-256 variant needs Android 8).
 * tools/policy_tool.py pin 4821  prints the same format for use in a remote policy.
 */
object Pin {
    private const val ITER = 20_000

    fun hash(pin: String, salt: ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }, iter: Int = ITER): String {
        val h = derive(pin, salt, iter)
        val b = Base64.getEncoder()
        return "pbkdf2:$iter:${b.encodeToString(salt)}:${b.encodeToString(h)}"
    }

    fun verify(pin: String, stored: String?): Boolean {
        if (stored.isNullOrEmpty()) return false
        val parts = stored.split(":")
        if (parts.size != 4 || parts[0] != "pbkdf2") return false
        return try {
            val iter = parts[1].toInt()
            val salt = Base64.getDecoder().decode(parts[2])
            val want = Base64.getDecoder().decode(parts[3])
            MessageDigest.isEqual(derive(pin, salt, iter), want)
        } catch (_: Exception) {
            false
        }
    }

    fun isValidPin(pin: String) = pin.length in 4..12 && pin.all { it.isDigit() }

    private fun derive(pin: String, salt: ByteArray, iter: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iter, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
    }
}

/** Slows down PIN guessing: after 5 wrong tries, wait 1 min, then 2, 4, 8 ... up to 1 hour. */
object PinLockout {
    fun waitMillis(failedAttempts: Int): Long {
        if (failedAttempts < 5) return 0
        val steps = (failedAttempts - 5).coerceAtMost(6)
        return (60_000L shl steps).coerceAtMost(3_600_000L)
    }
}
