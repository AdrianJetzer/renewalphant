package ch.waechter.http

import ch.waechter.benachrichtigung.Benachrichtigung
import ch.waechter.benachrichtigung.Benachrichtigungskanaele
import ch.waechter.benachrichtigung.Benachrichtigungskanal
import ch.waechter.benachrichtigung.EmailBenachrichtigungskanal
import ch.waechter.benachrichtigung.NtfyBenachrichtigungskanal
import ch.waechter.benachrichtigung.NtfyZugang
import ch.waechter.benachrichtigung.SmtpZugang
import ch.waechter.fachschicht.Empfaenger
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import ch.waechter.persistenz.Datenbank
import com.password4j.Argon2Function
import io.nayuki.qrcodegen.QrCode
import java.net.URLEncoder
import java.nio.file.Path
import kotlin.system.exitProcess
import kotlin.time.Clock

/**
 * Startet den Server. Mit dem Subkommando `setup-totp` richtet es stattdessen das TOTP-Geheimnis ein (ADR-0003).
 * Umgebungsvariablen: PORT, DATENBANK_PFAD, APP_URL, SMTP_*, NTFY_URL, NTFY_TOKEN und, für den Server, PASSWORT_HASH (Argon2id im PHC-Format).
 */
fun main(args: Array<String>) {
    val datenbankpfad = Path.of(System.getenv("DATENBANK_PFAD") ?: "daten/waechter.db")
    when (args.firstOrNull()) {
        null -> serverStarten(datenbankpfad)
        "setup-totp" -> totpEinrichtenUndZeigen(datenbankpfad)
        else -> {
            System.err.println("Unbekanntes Subkommando: ${args.first()}. Bekannt ist nur setup-totp.")
            exitProcess(2)
        }
    }
}

private fun serverStarten(datenbankpfad: Path) {
    // Ein kaputter Hash liesse jede Anmeldung scheitern und in die Sperre laufen: lieber gar nicht erst starten.
    val passwortHash = System.getenv("PASSWORT_HASH")
        ?.takeIf { it.startsWith("\$argon2id\$") && runCatching { Argon2Function.getInstanceFromHash(it) }.isSuccess }
        ?: run {
            System.err.println("PASSWORT_HASH fehlt oder ist kein gültiger Argon2id-Hash (\$argon2id\$v=19\$m=…).")
            exitProcess(1)
        }
    if (Datenbank(datenbankpfad).zugang.totpGeheimnis() == null) {
        System.err.println("Warnung: Es ist noch kein TOTP-Geheimnis eingerichtet, Anmelden ist so nicht möglich. Erst `setup-totp` ausführen.")
    }
    val abhaengigkeiten = Abhaengigkeiten(
        uhr = Clock.System,
        datenbankpfad = datenbankpfad,
        benachrichtigungskanaele = Benachrichtigungskanaele(email = emailBenachrichtigungskanal(), push = ntfyBenachrichtigungskanal()),
        passwortHash = passwortHash,
        appUrl = System.getenv("APP_URL") ?: "http://localhost:5173",
    )
    val port = System.getenv("PORT")?.toInt() ?: 8080
    embeddedServer(Netty, port = port) { vertragsWaechter(abhaengigkeiten) }.start(wait = true)
}

/** Ersetzt das TOTP-Geheimnis und zeigt es als QR-Code und als Klartext-Schlüssel für die Authenticator-App. */
private fun totpEinrichtenUndZeigen(datenbankpfad: Path) {
    val geheimnis = totpEinrichten(datenbankpfad)
    val name = URLEncoder.encode("Vertrags-Wächter", Charsets.UTF_8).replace("+", "%20")
    val uri = "otpauth://totp/$name?secret=$geheimnis&issuer=$name&algorithm=SHA1&digits=6&period=${Totp.SCHRITT_SEKUNDEN}"
    println()
    println(qrFuersTerminal(QrCode.encodeText(uri, QrCode.Ecc.MEDIUM)))
    println("Mit der Authenticator-App scannen oder den Schlüssel von Hand eingeben:")
    println()
    println("    ${geheimnis.chunked(4).joinToString(" ")}")
    println()
    println("Das bisherige TOTP-Geheimnis gilt nicht mehr, und alle Sessions sind beendet.")
}

/** Zwei Modulzeilen pro Textzeile mit Halbblöcken, dunkel auf hell, mit dem vorgeschriebenen Rand von vier Modulen. */
private fun qrFuersTerminal(qr: QrCode): String {
    val rand = 4
    fun dunkel(x: Int, y: Int) = x in 0 until qr.size && y in 0 until qr.size && qr.getModule(x, y)
    return buildString {
        for (y in -rand until qr.size + rand step 2) {
            for (x in -rand until qr.size + rand) {
                append(
                    when (dunkel(x, y) to dunkel(x, y + 1)) {
                        true to true -> ' '
                        true to false -> '▄'
                        false to true -> '▀'
                        else -> '█'
                    },
                )
            }
            append('\n')
        }
    }
}

/**
 * Der E-Mail-Versand über SMTP (Brevo). Zugangsdaten aus SMTP_HOST, SMTP_PORT, SMTP_BENUTZER, SMTP_PASSWORT und SMTP_ABSENDER.
 * Fehlen sie, startet der Server trotzdem; jeder Versand scheitert dann mit einer klaren Meldung und wird erneut versucht.
 */
private fun emailBenachrichtigungskanal(): Benachrichtigungskanal {
    val werte = listOf("SMTP_HOST", "SMTP_BENUTZER", "SMTP_PASSWORT", "SMTP_ABSENDER").associateWith { System.getenv(it) }
    val fehlend = werte.filterValues { it.isNullOrBlank() }.keys
    if (fehlend.isNotEmpty()) {
        System.err.println("Warnung: E-Mail-Versand ist nicht eingerichtet, es fehlt ${fehlend.joinToString()}.")
        return NochNichtAngebunden("Der E-Mail-Versand ist nicht eingerichtet (es fehlt ${fehlend.joinToString()}).")
    }
    val port = System.getenv("SMTP_PORT")?.let { text ->
        text.toIntOrNull() ?: return NochNichtAngebunden("SMTP_PORT ist keine Zahl: $text").also { System.err.println("Warnung: SMTP_PORT ist keine Zahl: $text") }
    } ?: 587
    return EmailBenachrichtigungskanal(
        SmtpZugang(
            host = werte.getValue("SMTP_HOST")!!,
            port = port,
            benutzer = werte.getValue("SMTP_BENUTZER")!!,
            passwort = werte.getValue("SMTP_PASSWORT")!!,
            absender = werte.getValue("SMTP_ABSENDER")!!,
        ),
    )
}

/** Push über ntfy: Basis-URL aus NTFY_URL, Token aus NTFY_TOKEN (optional, wenn das Topic frei beschreibbar ist). */
private fun ntfyBenachrichtigungskanal(): Benachrichtigungskanal {
    val url = System.getenv("NTFY_URL")?.takeIf { it.isNotBlank() }
        ?: return NochNichtAngebunden("Push ist nicht eingerichtet (es fehlt NTFY_URL).").also {
            System.err.println("Warnung: Push ist nicht eingerichtet, es fehlt NTFY_URL.")
        }
    return NtfyBenachrichtigungskanal(NtfyZugang(url, System.getenv("NTFY_TOKEN")?.takeIf { it.isNotBlank() }))
}

/** Platzhalter für einen Benachrichtigungskanal, der (noch) nicht angebunden ist: Jeder Versand scheitert. */
private class NochNichtAngebunden(private val grund: String) : Benachrichtigungskanal {
    override suspend fun senden(benachrichtigung: Benachrichtigung, empfaenger: Empfaenger) = error(grund)
}
