package ch.waechter.http

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** Die SHA-1-Testvektoren aus RFC 6238, Anhang B. Sechs Stellen sind die letzten sechs der achtstelligen Werte. */
class TotpTest {
    // ASCII „12345678901234567890“ in Base32
    private val geheimnis = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"

    @Test
    fun `die Codes stimmen mit den Testvektoren aus RFC 6238 überein`() {
        val faelle = mapOf(
            59L to "287082",
            1111111109L to "081804",
            1111111111L to "050471",
            1234567890L to "005924",
            2000000000L to "279037",
            20000000000L to "353130",
        )
        for ((sekunden, code) in faelle) {
            assertEquals(code, Totp.code(geheimnis, Instant.fromEpochSeconds(sekunden)), "T = $sekunden")
        }
    }
}
