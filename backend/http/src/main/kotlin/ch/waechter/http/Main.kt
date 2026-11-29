package ch.waechter.http

import ch.waechter.benachrichtigung.Benachrichtigung
import ch.waechter.benachrichtigung.Benachrichtigungskanaele
import ch.waechter.benachrichtigung.Benachrichtigungskanal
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
 * Umgebungsvariablen: PORT, DATENBANK_PFAD und, für den Server, PASSWORT_HASH (Argon2id im PHC-Format).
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
        benachrichtigungskanaele = Benachrichtigungskanaele(email = NochNichtAngebunden, push = NochNichtAngebunden),
        passwortHash = passwortHash,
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

/** Platzhalter, bis E-Mail (Brevo) und Push (ntfy) angebunden sind. */
private object NochNichtAngebunden : Benachrichtigungskanal {
    override suspend fun senden(benachrichtigung: Benachrichtigung) =
        error("Dieser Benachrichtigungskanal ist noch nicht angebunden.")
}
