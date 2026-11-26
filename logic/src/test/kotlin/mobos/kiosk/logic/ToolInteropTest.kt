package mobos.kiosk.logic

import mobos.kiosk.logic.policy.Pin
import mobos.kiosk.logic.policy.PolicyParser
import mobos.kiosk.logic.policy.SignatureVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Proves tools/policy_tool.py (Python) and the phone (Kotlin) agree on signatures and PIN hashes.
 * These values were produced once by the Python tool with a throwaway key.
 */
class ToolInteropTest {
    private val pem = """-----BEGIN PUBLIC KEY-----
MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEdrPdJQR0ly6U/YWmzw4uEIJ+Na/e
MyKcXIordHLmKyUcKZHoOo8B7QFApXXUm+QG8F5H5tyiA3zo/h3XlecUPg==
-----END PUBLIC KEY-----"""
    private val signed = """{
  "payload": "eyJzZXJpYWwiOjEsImRldmljZXMiOlsiKiJdLCJzZXR0aW5ncyI6eyJtb2RlIjoidG9rZW4ifX0=",
  "sig": "MEUCIECmVq3txJRf12hq1/aTz6iec5UHcD0pgk1VDMYkSM/7AiEAz039zOZslEDw/RWCL2bl741IEnCFTWVCbf7jyu04ZWA="
}"""

    @Test fun pythonSignatureVerifies() {
        val p = PolicyParser.parseSigned(signed, SignatureVerifier(pem))
        assertEquals(1L, p.serial)
        assertEquals("token", p.settings.mode)
    }

    @Test fun pythonPinHashVerifies() = assertTrue(Pin.verify("4821", "pbkdf2:20000:Xof9QOZhLYoc0qdbpd23JQ==:W4/2JY85RySnYk9B3eEPtUOzCQXpCbMuyXKVySnVHVA="))
}
