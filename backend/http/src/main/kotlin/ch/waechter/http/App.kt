package ch.waechter.http

import ch.waechter.benachrichtigung.Benachrichtigungskanaele
import ch.waechter.fachschicht.Vertrag
import ch.waechter.persistenz.Datenbank
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receiveText
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import java.nio.file.Path
import java.util.UUID
import kotlin.time.Clock

/** Was die App von aussen bekommt, damit es sich im Test ersetzen lässt. */
class Abhaengigkeiten(
    val uhr: Clock,
    val datenbankpfad: Path,
    val benachrichtigungskanaele: Benachrichtigungskanaele,
)

private val eingabeJson = Json { ignoreUnknownKeys = true }

/** Zeitzone für „heute“. Kommt später aus den Einstellungen. */
private val ZEITZONE = TimeZone.of("Europe/Zurich")

fun Application.vertragsWaechter(abhaengigkeiten: Abhaengigkeiten) {
    val vertraege = Datenbank(abhaengigkeiten.datenbankpfad).vertraege
    fun heute(): LocalDate = abhaengigkeiten.uhr.now().toLocalDateTime(ZEITZONE).date
    fun antwort(v: Vertrag) = VertragAntwort.von(v, heute())

    install(ContentNegotiation) { json() }

    routing {
        route("/api/vertraege") {
            get {
                call.respond(vertraege.alle().map(::antwort))
            }
            post {
                val eingabe = call.vertragEingabeLesen() ?: return@post
                when (val ergebnis = eingabe.pruefen(id = UUID.randomUUID().toString())) {
                    is Pruefergebnis.Ungueltig -> call.respond(HttpStatusCode.UnprocessableEntity, Validierungsfehler(ergebnis.fehler))
                    is Pruefergebnis.Gueltig -> {
                        vertraege.erfassen(ergebnis.vertrag)
                        call.response.header(HttpHeaders.Location, "/api/vertraege/${ergebnis.vertrag.id}")
                        call.respond(HttpStatusCode.Created, antwort(ergebnis.vertrag))
                    }
                }
            }
            get("/{id}") {
                val vertrag = vertraege.finden(call.parameters["id"]!!)
                if (vertrag == null) call.vertragNichtGefunden() else call.respond(antwort(vertrag))
            }
            put("/{id}") {
                val eingabe = call.vertragEingabeLesen() ?: return@put
                when (val ergebnis = eingabe.pruefen(id = call.parameters["id"]!!)) {
                    is Pruefergebnis.Ungueltig -> call.respond(HttpStatusCode.UnprocessableEntity, Validierungsfehler(ergebnis.fehler))
                    is Pruefergebnis.Gueltig ->
                        if (vertraege.ersetzen(ergebnis.vertrag)) call.respond(antwort(ergebnis.vertrag)) else call.vertragNichtGefunden()
                }
            }
        }
    }
}

/** Liest den Vertrag aus der Anfrage. Ist sie kein lesbares JSON-Objekt, antwortet es mit 400 und liefert null. */
private suspend fun ApplicationCall.vertragEingabeLesen(): VertragEingabe? =
    try {
        eingabeJson.decodeFromString<VertragEingabe>(receiveText())
    } catch (_: IllegalArgumentException) { // auch SerializationException
        respond(HttpStatusCode.BadRequest, Fehler("Die Anfrage ist kein lesbares JSON-Objekt."))
        null
    }

private suspend fun ApplicationCall.vertragNichtGefunden() =
    respond(HttpStatusCode.NotFound, Fehler("Diesen Vertrag gibt es nicht."))
