package mobos.kiosk.logic.policy

import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Checks that a policy/update file really came from the owner.
 *
 * The owner keeps a PRIVATE key (on their laptop, or as a GitHub secret). The phone only has the
 * PUBLIC key (built into the APK from keys/policy_public.pem). A public key can only CHECK
 * signatures, never make them, so nothing secret is stored on the phone.
 *
 * Algorithm: ECDSA P-256 with SHA-256 ("SHA256withECDSA"), DER signature, base64.
 * Chosen because every Android version we support (7+) has it built in.
 * tools/policy_tool.py makes keys and signs files with the same algorithm.
 */
class SignatureVerifier(publicKeyPem: String) {

    private val key: PublicKey = parsePem(publicKeyPem)

    fun verify(data: ByteArray, signatureB64: String): Boolean = try {
        val s = Signature.getInstance("SHA256withECDSA")
        s.initVerify(key)
        s.update(data)
        s.verify(Base64.getDecoder().decode(signatureB64.trim()))
    } catch (_: Exception) {
        false
    }

    companion object {
        fun parsePem(pem: String): PublicKey {
            val body = pem.lineSequence()
                .filterNot { it.startsWith("-----") }
                .joinToString("") { it.trim() }
            require(body.isNotEmpty()) { "empty public key" }
            val der = Base64.getDecoder().decode(body)
            return KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(der))
        }

        /** True if the text looks like a real PEM public key (used to decide if remote mgmt is on). */
        fun isUsable(pem: String?): Boolean =
            pem != null && pem.contains("BEGIN PUBLIC KEY") && try { parsePem(pem); true } catch (_: Exception) { false }
    }
}
