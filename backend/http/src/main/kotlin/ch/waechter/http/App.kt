package ch.waechter.http

import ch.waechter.benachrichtigung.Benachrichtigungskanaele
import ch.waechter.fachschicht.Vertrag
import ch.waechter.persistenz.Datenbank
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import java.nio.file.Path
import kotlin.time.Clock

/** Was die App von aussen bekommt, damit es sich im Test ersetzen lässt. */
class Abhaengigkeiten(
    val uhr: Clock,
    val datenbankpfad: Path,
    val benachrichtigungskanaele: Benachrichtigungskanaele,
)

fun Application.vertragsWaechter(abhaengigkeiten: Abhaengigkeiten) {
    val vertraege = Datenbank(abhaengigkeiten.datenbankpfad).vertraege

    install(ContentNegotiation) { json() }

    routing {
        route("/api") {
            get("/vertraege") {
                call.respond(vertraege.alle().map(::VertragDto))
            }
        }
    }
}

@Serializable
private data class VertragDto(val id: String, val name: String, val anbieter: String) {
    constructor(v: Vertrag) : this(v.id, v.name, v.anbieter)
}
