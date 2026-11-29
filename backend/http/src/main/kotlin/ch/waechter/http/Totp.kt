package ch.waechter.http

import ch.waechter.persistenz.Datenbank
import java.nio.file.Path
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.time.Instant

/** Codes nach RFC 6238: HMAC-SHA1, Schritte von 30 Sekunden, sechs Stellen. Das TOTP-Geheimnis ist Base32-kodiert. */
object Totp {
    const val SCHRITT_SEKUNDEN = 30L
    private const val STELLEN = 6

    fun schritt(zeitpunkt: Instant): Long = Math.floorDiv(zeitpunkt.epochSeconds, SCHRITT_SEKUNDEN)

    fun code(geheimnis: String, zeitpunkt: Instant): String = code(geheimnis, schritt(zeitpunkt))

    fun code(geheimnis: String, schritt: Long): String {
        val mac = Mac.getInstance("HmacSHA1").apply { init(SecretKeySpec(base32Lesen(geheimnis), "HmacSHA1")) }
        val hash = mac.doFinal(java.nio.ByteBuffer.allocate(8).putLong(schritt).array())
        // Dynamic Truncation (RFC 4226, Abschnitt 5.3)
        val versatz = hash.last().toInt() and 0x0f
        val zahl = ((hash[versatz].toInt() and 0x7f) shl 24) or
            ((hash[versatz + 1].toInt() and 0xff) shl 16) or
            ((hash[versatz + 2].toInt() and 0xff) shl 8) or
            (hash[versatz + 3].toInt() and 0xff)
        return (zahl % 1_000_000).toString().padStart(STELLEN, '0')
    }

    /** 20 zufällige Bytes (160 Bit, wie von RFC 4226 empfohlen), Base32-kodiert. */
    fun geheimnisErzeugen(zufall: SecureRandom = SecureRandom()): String =
        base32Schreiben(ByteArray(20).also(zufall::nextBytes))

    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    private fun base32Schreiben(bytes: ByteArray): String = buildString {
        var puffer = 0
        var bits = 0
        for (b in bytes) {
            puffer = (puffer shl 8) or (b.toInt() and 0xff)
            bits += 8
            while (bits >= 5) {
                append(ALPHABET[(puffer shr (bits - 5)) and 0x1f])
                bits -= 5
            }
        }
        if (bits > 0) append(ALPHABET[(puffer shl (5 - bits)) and 0x1f])
    }

    private fun base32Lesen(text: String): ByteArray {
        val ausgabe = java.io.ByteArrayOutputStream()
        var puffer = 0
        var bits = 0
        for (zeichen in text.uppercase().filter { it != '=' && !it.isWhitespace() }) {
            val wert = ALPHABET.indexOf(zeichen)
            require(wert >= 0) { "Kein Base32-Zeichen: $zeichen" }
            puffer = (puffer shl 5) or wert
            bits += 5
            if (bits >= 8) {
                ausgabe.write((puffer shr (bits - 8)) and 0xff)
                bits -= 8
            }
        }
        return ausgabe.toByteArray()
    }
}

/** Erzeugt ein neues TOTP-Geheimnis und ersetzt das alte in der Datenbank. Grundlage von `setup-totp`. */
fun totpEinrichten(datenbankpfad: Path): String {
    val geheimnis = Totp.geheimnisErzeugen()
    Datenbank(datenbankpfad).zugang.totpGeheimnisSetzen(geheimnis)
    return geheimnis
}
