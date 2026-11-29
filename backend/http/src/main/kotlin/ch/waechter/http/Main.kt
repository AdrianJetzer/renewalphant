package ch.waechter.http

import ch.waechter.benachrichtigung.Benachrichtigung
import ch.waechter.benachrichtigung.Benachrichtigungskanaele
import ch.waechter.benachrichtigung.Benachrichtigungskanal
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import java.nio.file.Path
import kotlin.time.Clock

fun main() {
    val abhaengigkeiten = Abhaengigkeiten(
        uhr = Clock.System,
        datenbankpfad = Path.of(System.getenv("DATENBANK_PFAD") ?: "daten/waechter.db"),
        benachrichtigungskanaele = Benachrichtigungskanaele(email = NochNichtAngebunden, push = NochNichtAngebunden),
    )
    val port = System.getenv("PORT")?.toInt() ?: 8080
    embeddedServer(Netty, port = port) { vertragsWaechter(abhaengigkeiten) }.start(wait = true)
}

/** Platzhalter, bis E-Mail (Brevo) und Push (ntfy) angebunden sind. */
private object NochNichtAngebunden : Benachrichtigungskanal {
    override suspend fun senden(benachrichtigung: Benachrichtigung) =
        error("Dieser Benachrichtigungskanal ist noch nicht angebunden.")
}
