package ch.waechter.http

import ch.waechter.benachrichtigung.Benachrichtigungskanaele
import ch.waechter.fachschicht.Kuendigung
import ch.waechter.fachschicht.Status
import ch.waechter.fachschicht.Vertrag
import ch.waechter.fachschicht.auswerten
import ch.waechter.fachschicht.kuendigungsterminVerstoss
import ch.waechter.fachschicht.kuendigungsterminVorschlag
import ch.waechter.fachschicht.uebersicht
import ch.waechter.fachschicht.vertragsbeginnVerstoss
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
import io.ktor.server.routing.delete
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
        get("/api/uebersicht") {
            call.respond(UebersichtAntwort.von(uebersicht(vertraege.alle(), heute())))
        }
        route("/api/vertraege") {
            get {
                val filter = call.request.queryParameters.getAll("status")
                    ?.map { name -> Status.entries.firstOrNull { it.name == name } ?: return@get call.unbekannterStatus(name) }
                    ?.toSet()
                    ?: setOf(Status.AKTIV, Status.GEKUENDIGT)
                val heute = heute()
                call.respond(vertraege.alle().map { VertragAntwort.von(it, heute) }.filter { it.status in filter })
            }
            post {
                val eingabe = call.eingabeLesen<VertragEingabe>() ?: return@post
                when (val ergebnis = eingabe.pruefen(id = UUID.randomUUID().toString())) {
                    is Pruefergebnis.Ungueltig -> call.ungueltig(ergebnis.fehler)
                    is Pruefergebnis.Gueltig -> {
                        vertraege.erfassen(ergebnis.vertrag)
                        call.response.header(HttpHeaders.Location, "/api/vertraege/${ergebnis.vertrag.id}")
                        call.respond(HttpStatusCode.Created, antwort(ergebnis.vertrag))
                    }
                }
            }
            get("/{id}") {
                val vertrag = vertraege.finden(call.parameters["id"]!!) ?: return@get call.vertragNichtGefunden()
                call.respond(antwort(vertrag))
            }
            put("/{id}") {
                val bisher = vertraege.finden(call.parameters["id"]!!) ?: return@put call.vertragNichtGefunden()
                val eingabe = call.eingabeLesen<VertragEingabe>() ?: return@put
                when (val ergebnis = eingabe.pruefen(bisher.id)) {
                    is Pruefergebnis.Ungueltig -> call.ungueltig(ergebnis.fehler)
                    is Pruefergebnis.Gueltig -> {
                        // Die Kündigung gehört nicht zu den bearbeitbaren Angaben und bleibt erhalten.
                        val vertrag = ergebnis.vertrag.copy(kuendigung = bisher.kuendigung)
                        vertragsbeginnVerstoss(vertrag.vertragsbeginn, vertrag.kuendigung)?.let {
                            return@put call.ungueltig(mapOf("vertragsbeginn" to it))
                        }
                        vertraege.ersetzen(vertrag)
                        call.respond(antwort(vertrag))
                    }
                }
            }
            route("/{id}/kuendigung") {
                post {
                    val vertrag = vertraege.finden(call.parameters["id"]!!) ?: return@post call.vertragNichtGefunden()
                    val heute = heute()
                    if (vertrag.auswerten(heute).status == Status.BEENDET) {
                        return@post call.falscherStatus("Ein beendeter Vertrag lässt sich nicht mehr kündigen.")
                    }
                    val eingabe = call.eingabeLesen<KuendigungEingabe>(leerErlaubt = true) ?: return@post
                    val termin = when (val text = eingabe.kuendigungstermin) {
                        null -> vertrag.kuendigungsterminVorschlag(heute)
                            ?: return@post call.ungueltig(mapOf("kuendigungstermin" to "Bitte einen Kündigungstermin angeben."))
                        else -> runCatching { LocalDate.parse(text) }.getOrNull()
                            ?: return@post call.ungueltig(mapOf("kuendigungstermin" to "Der Kündigungstermin ist kein gültiges Datum."))
                    }
                    kuendigungsterminVerstoss(termin, vertrag.vertragsbeginn)?.let {
                        return@post call.ungueltig(mapOf("kuendigungstermin" to it))
                    }
                    val gekuendigt = vertrag.copy(kuendigung = Kuendigung(termin))
                    vertraege.ersetzen(gekuendigt)
                    call.respond(antwort(gekuendigt))
                }
                delete {
                    val vertrag = vertraege.finden(call.parameters["id"]!!) ?: return@delete call.vertragNichtGefunden()
                    if (vertrag.auswerten(heute()).status != Status.GEKUENDIGT) {
                        return@delete call.falscherStatus("Nur die Kündigung eines gekündigten, noch nicht beendeten Vertrags lässt sich zurücknehmen.")
                    }
                    val aktiv = vertrag.copy(kuendigung = null)
                    vertraege.ersetzen(aktiv)
                    call.respond(antwort(aktiv))
                }
            }
        }
    }
}

/** Liest die Eingabe aus der Anfrage. Ist sie kein lesbares JSON-Objekt, antwortet es mit 400 und liefert null. */
private suspend inline fun <reified T> ApplicationCall.eingabeLesen(leerErlaubt: Boolean = false): T? {
    val text = receiveText().ifBlank { if (leerErlaubt) "{}" else "" }
    return try {
        eingabeJson.decodeFromString<T>(text)
    } catch (_: IllegalArgumentException) { // auch SerializationException
        respond(HttpStatusCode.BadRequest, Fehler("Die Anfrage ist kein lesbares JSON-Objekt."))
        null
    }
}

private suspend fun ApplicationCall.ungueltig(fehler: Map<String, String>) =
    respond(HttpStatusCode.UnprocessableEntity, Validierungsfehler(fehler))

private suspend fun ApplicationCall.vertragNichtGefunden() =
    respond(HttpStatusCode.NotFound, Fehler("Diesen Vertrag gibt es nicht."))

private suspend fun ApplicationCall.falscherStatus(meldung: String) =
    respond(HttpStatusCode.Conflict, Fehler(meldung))

private suspend fun ApplicationCall.unbekannterStatus(name: String) =
    respond(HttpStatusCode.BadRequest, Fehler("Diesen Status gibt es nicht: $name"))
