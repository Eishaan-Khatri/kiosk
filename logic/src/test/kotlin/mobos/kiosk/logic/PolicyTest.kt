package mobos.kiosk.logic

import mobos.kiosk.logic.policy.Pin
import mobos.kiosk.logic.policy.PinLockout
import mobos.kiosk.logic.policy.PolicyException
import mobos.kiosk.logic.policy.PolicyGate
import mobos.kiosk.logic.policy.PolicyParser
import mobos.kiosk.logic.policy.SignatureVerifier
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

class PolicyTest {
    private val kp = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val pem = "-----BEGIN PUBLIC KEY-----\n" +
        Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(kp.public.encoded) + "\n-----END PUBLIC KEY-----\n"
    private val verifier = SignatureVerifier(pem)

    private fun sign(payload: String): String {
        val bytes = payload.toByteArray()
        val sig = Signature.getInstance("SHA256withECDSA").apply { initSign(kp.private); update(bytes) }.sign()
        return JSONObject().put("payload", Base64.getEncoder().encodeToString(bytes))
            .put("sig", Base64.getEncoder().encodeToString(sig)).toString()
    }

    private val sample = """{"serial":5,"devices":["*"],"settings":{"mode":"token","language":"hi","pollMinutes":5,"firewall":true},
        "update":{"versionCode":9,"url":"https://example.com/k.apk","sha256":"${"a".repeat(64)}"},
        "commands":[{"id":"c1","type":"lock","devices":["dev1"]},{"id":"c2","type":"wipe","devices":["*"]},{"id":"c3","type":"reboot"}]}"""

    @Test fun signedRoundTrip() {
        val p = PolicyParser.parseSigned(sign(sample), verifier)
        assertEquals(5L, p.serial)
        assertEquals("token", p.settings.mode)
        assertEquals(15, p.settings.pollMinutes)          // clamped to the minimum
        assertEquals(true, p.settings.firewall)
        assertEquals(null, p.settings.kiosk)              // not given = leave alone
        assertEquals(9, p.update!!.versionCode)
        assertEquals(listOf("c1"), p.commands.map { it.id }) // wipe-all and no-target commands dropped
    }

    @Test fun tamperedRejected() {
        val env = JSONObject(sign(sample))
        val evil = sample.replace("\"token\"", "\"payments\"")
        env.put("payload", Base64.getEncoder().encodeToString(evil.toByteArray()))
        try { PolicyParser.parseSigned(env.toString(), verifier); fail() } catch (e: PolicyException) { assertEquals("bad signature", e.message) }
    }

    @Test fun otherKeyRejected() {
        val other = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val bytes = sample.toByteArray()
        val sig = Signature.getInstance("SHA256withECDSA").apply { initSign(other.private); update(bytes) }.sign()
        assertFalse(verifier.verify(bytes, Base64.getEncoder().encodeToString(sig)))
    }

    @Test fun httpRejected() {
        try { PolicyParser.parse("""{"serial":1,"settings":{"heartbeatUrl":"http://x.com"}}"""); fail() } catch (_: PolicyException) {}
    }

    @Test fun gate() {
        val p = PolicyParser.parse(sample)
        assertEquals(PolicyGate.Result.Apply, PolicyGate.check(p, 4, "dev1", 0))
        assertTrue(PolicyGate.check(p, 5, "dev1", 0) is PolicyGate.Result.Skip)   // replay
        val expired = PolicyParser.parse("""{"serial":9,"expires":"2020-01-01T00:00:00Z"}""")
        assertTrue(PolicyGate.check(expired, 0, "d", System.currentTimeMillis()) is PolicyGate.Result.Skip)
        val targeted = PolicyParser.parse("""{"serial":9,"devices":["abc"]}""")
        assertTrue(PolicyGate.check(targeted, 0, "xyz", 0) is PolicyGate.Result.Skip)
        assertEquals(listOf("c1"), PolicyGate.pendingCommands(p, "dev1", emptySet()).map { it.id })
        assertEquals(emptyList<String>(), PolicyGate.pendingCommands(p, "dev1", setOf("c1")).map { it.id })
        assertEquals(emptyList<String>(), PolicyGate.pendingCommands(p, "dev2", emptySet()).map { it.id })
    }

    @Test fun pin() {
        val h = Pin.hash("4821")
        assertTrue(Pin.verify("4821", h))
        assertFalse(Pin.verify("4822", h))
        assertFalse(Pin.verify("4821", null))
        assertFalse(Pin.verify("4821", "garbage"))
        assertTrue(Pin.isValidPin("0000")); assertFalse(Pin.isValidPin("12a4")); assertFalse(Pin.isValidPin("123"))
        assertEquals(0L, PinLockout.waitMillis(4))
        assertEquals(60_000L, PinLockout.waitMillis(5))
        assertEquals(120_000L, PinLockout.waitMillis(6))
        assertEquals(3_600_000L, PinLockout.waitMillis(50))
    }

    @Test fun pemCheck() {
        assertTrue(SignatureVerifier.isUsable(pem))
        assertFalse(SignatureVerifier.isUsable(""))
        assertFalse(SignatureVerifier.isUsable("-----BEGIN PUBLIC KEY-----\nAAAA\n-----END PUBLIC KEY-----"))
    }
}
