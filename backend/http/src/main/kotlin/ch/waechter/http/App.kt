package ch.waechter.http

import ch.waechter.benachrichtigung.Benachrichtigungskanaele
import ch.waechter.benachrichtigung.testBenachrichtigung
import ch.waechter.fachschicht.Benachrichtigungskanalart
import ch.waechter.fachschicht.Einstellungen
import ch.waechter.fachschicht.hat
import kotlinx.coroutines.CancellationException
import ch.waechter.fachschicht.Kuendigung
import ch.waechter.fachschicht.Status
import ch.waechter.fachschicht.Vertrag
import ch.waechter.fachschicht.auswerten
import ch.waechter.fachschicht.kuendigungsterminVerstoss
import ch.waechter.fachschicht.kuendigungsterminVorschlag
import ch.waechter.fachschicht.mitStandDerKurse
import ch.waechter.fachschicht.uebersicht
import ch.waechter.fachschicht.vertragsbeginnVerstoss
import ch.waechter.persistenz.Datenbank
import ch.waechter.persistenz.EinstellungenRepository
import ch.waechter.persistenz.VertragRepository
import ch.waechter.fachschicht.kuendigungsschreiben
import io.ktor.http.ContentDisposition
import io.ktor.http.ContentType
import io.ktor.http.withCharset
import io.ktor.server.request.acceptItems
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.server.routing.RouteSelector
import io.ktor.server.routing.RouteSelectorEvaluation
import io.ktor.server.routing.RoutingResolveContext
import io.ktor.server.routing.Route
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
    /** Argon2id-Hash des Passworts im PHC-Format, aus der Umgebungsvariable PASSWORT_HASH (ADR-0003). */
    val passwortHash: String,
    /** Wo die App erreichbar ist, für Links in Benachrichtigungen, z. B. https://waechter.example.ch. */
    val appUrl: String,
    /** Im Test aus: Dort stösst der Test den Benachrichtigungslauf selbst an. */
    val zeitplanStarten: Boolean = true,
)

private val eingabeJson = Json { ignoreUnknownKeys = true }

fun Application.vertragsWaechter(abhaengigkeiten: Abhaengigkeiten): Benachrichtigungslauf {
    val datenbank = Datenbank(abhaengigkeiten.datenbankpfad)
    val vertraege = datenbank.vertraege
    val zugang = Zugang(abhaengigkeiten.uhr, abhaengigkeiten.passwortHash, datenbank.zugang)
    val einstellungen = datenbank.einstellungen
    val lauf = Benachrichtigungslauf(abhaengigkeiten.uhr, datenbank, abhaengigkeiten.benachrichtigungskanaele, abhaengigkeiten.appUrl)
    if (abhaengigkeiten.zeitplanStarten) lauf.zeitplanStarten(this)
    /** „Heute“ in der Zeitzone aus den Einstellungen. */
    fun heute(e: Einstellungen): LocalDate = abhaengigkeiten.uhr.now().toLocalDateTime(e.zeitzone).date
    fun heute(): LocalDate = heute(einstellungen.lesen())

    install(ContentNegotiation) { json() }

    routing {
        route("/api/session") {
            post {
                val eingabe = call.eingabeLesen<AnmeldungEingabe>() ?: return@post
                when (val ergebnis = zugang.anmelden(eingabe.passwort, eingabe.code)) {
                    is Zugang.Ergebnis.Angemeldet -> {
                        call.sessionCookieSetzen(ergebnis.session, SESSION_DAUER.inWholeSeconds)
                        call.respond(HttpStatusCode.NoContent)
                    }
                    Zugang.Ergebnis.PasswortOderCodeFalsch -> call.respond(HttpStatusCode.Unauthorized, Fehler("Passwort oder Code ist falsch."))
                    is Zugang.Ergebnis.Gesperrt -> {
                        val sekunden = ergebnis.nochFuer.inWholeSeconds.coerceAtLeast(1)
                        call.response.header(HttpHeaders.RetryAfter, sekunden.toString())
                        call.respond(HttpStatusCode.TooManyRequests, Fehler("Zu viele Fehlversuche. Bitte in ${wartezeit(sekunden)} erneut versuchen."))
                    }
                }
            }
            delete {
                call.request.cookies[SESSION_COOKIE]?.let(zugang::abmelden)
                call.sessionCookieSetzen("", maxAge = 0)
                call.respond(HttpStatusCode.NoContent)
            }
        }
        route("/api") {
            nurMitSession(zugang) {
                get("/uebersicht") {
                    val e = einstellungen.lesen()
                    call.respond(UebersichtAntwort.von(uebersicht(vertraege.alle(), heute(e), e.vorlaufzeiten, e.umrechnungskurse)))
                }
                route("/einstellungen") {
                    get { call.respond(EinstellungenJson.von(einstellungen.lesen())) }
                    post("/test-benachrichtigung") {
                        val art = (call.eingabeLesen<TestBenachrichtigungEingabe>(leerErlaubt = true) ?: return@post).benachrichtigungskanal
                        val empfaenger = einstellungen.lesen().benachrichtigung.empfaenger
                        val texte = TEST_BENACHRICHTIGUNG_TEXTE.getValue(art)
                        if (!empfaenger.hat(art)) {
                            return@post call.respond(HttpStatusCode.UnprocessableEntity, Fehler("Bitte zuerst ${texte.empfaenger} in den Einstellungen speichern."))
                        }
                        try {
                            abhaengigkeiten.benachrichtigungskanaele.fuer(art).senden(testBenachrichtigung(art, abhaengigkeiten.appUrl), empfaenger)
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            return@post call.respond(HttpStatusCode.BadGateway, Fehler("${texte.gescheitert}: ${e.message ?: e::class.simpleName}"))
                        }
                        call.respond(HttpStatusCode.NoContent)
                    }
                    put {
                        val eingabe = call.eingabeLesen<EinstellungenJson>() ?: return@put
                        when (val ergebnis = eingabe.pruefen()) {
                            is Einstellungspruefung.Ungueltig -> call.ungueltig(ergebnis.fehler)
                            is Einstellungspruefung.Gueltig -> {
                                val neu = ergebnis.einstellungen.mitStandDerKurse(bisher = einstellungen.lesen().umrechnungskurse, heute = heute(ergebnis.einstellungen))
                                einstellungen.speichern(neu)
                                // Eine längere Vorlaufzeit oder eine andere Versandzeit soll sofort wirken, nicht erst morgen.
                                lauf.anstossen()
                                call.respond(EinstellungenJson.von(neu))
                            }
                        }
                    }
                }
                vertragsRouten(vertraege, einstellungen, ::heute)
            }
        }
    }
    return lauf
}

private fun Route.vertragsRouten(vertraege: VertragRepository, einstellungen: EinstellungenRepository, heute: () -> LocalDate) {
    fun antwort(v: Vertrag) = VertragAntwort.von(v, heute(), einstellungen.lesen().umrechnungskurse)
    route("/vertraege") {
        get("/{id}/kuendigungsschreiben") {
            // Fehler gehen als JSON hinaus, auch wenn der Client nur PDF oder Text annimmt; sonst machte Ktor daraus 406.
            val vertrag = vertraege.finden(call.parameters["id"]!!)
                ?: return@get call.fehlerAlsJson(HttpStatusCode.NotFound, "Diesen Vertrag gibt es nicht.")
            if (vertrag.auswerten(heute()).status == Status.BEENDET) {
                return@get call.fehlerAlsJson(HttpStatusCode.Conflict, "Ein beendeter Vertrag lässt sich nicht mehr kündigen.")
            }
            val schreiben = vertrag.kuendigungsschreiben(einstellungen.lesen().absenderdaten, heute())
                ?: return@get call.fehlerAlsJson(
                    HttpStatusCode.UnprocessableEntity,
                    "Für das Kündigungsschreiben fehlen deine Absenderdaten. Bitte Name und Anschrift in den Einstellungen erfassen.",
                )
            if (call.willText()) {
                call.respondText(schreiben.alsText(), ContentType.Text.Plain.withCharset(Charsets.UTF_8))
            } else {
                val datei = "Kuendigung-${dateiname(vertrag.name)}.pdf"
                call.response.header(HttpHeaders.ContentDisposition, ContentDisposition.Attachment.withParameter(ContentDisposition.Parameters.FileName, datei).toString())
                call.respondBytes(schreiben.alsPdf(), ContentType.Application.Pdf)
            }
        }
        get {
            val filter = call.request.queryParameters.getAll("status")
                ?.map { name -> Status.entries.firstOrNull { it.name == name } ?: return@get call.unbekannterStatus(name) }
                ?.toSet()
                ?: setOf(Status.AKTIV, Status.GEKUENDIGT)
            val heute = heute()
            val kurse = einstellungen.lesen().umrechnungskurse
            call.respond(vertraege.alle().map { VertragAntwort.von(it, heute, kurse) }.filter { it.status in filter })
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

private class TestBenachrichtigungTexte(val empfaenger: String, val gescheitert: String)

private val TEST_BENACHRICHTIGUNG_TEXTE = mapOf(
    Benachrichtigungskanalart.EMAIL to TestBenachrichtigungTexte("eine E-Mail-Adresse", "Die E-Mail liess sich nicht verschicken"),
    Benachrichtigungskanalart.PUSH to TestBenachrichtigungTexte("ein ntfy-Topic", "Die Push-Benachrichtigung liess sich nicht verschicken"),
)

private suspend fun ApplicationCall.fehlerAlsJson(status: HttpStatusCode, meldung: String) =
    respondText(Json.encodeToString(Fehler(meldung)), ContentType.Application.Json, status)

/**
 * Text nur auf ausdrücklichen Wunsch: wenn text/plain angefragt ist und lieber als ein PDF, wobei application/pdf,
 * application/ * und * / * für das PDF zählen. Ohne Accept-Kopfzeile oder bei Gleichstand gibt es das PDF.
 */
private fun ApplicationCall.willText(): Boolean {
    val angefragt = request.acceptItems().groupBy({ it.value.lowercase() }, { it.quality }).mapValues { (_, q) -> q.max() }
    val text = angefragt["text/plain"] ?: 0.0
    val pdf = listOf("application/pdf", "application/*", "*/*").maxOf { angefragt[it] ?: 0.0 }
    return text > 0.0 && text > pdf
}

/** Ein Dateiname nur aus ASCII-Buchstaben, Ziffern und Bindestrichen: „Café Straße Zürich“ → „Cafe-Strasse-Zuerich“. */
private fun dateiname(name: String): String {
    val umschrieben = name
        .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("Ä", "Ae").replace("Ö", "Oe").replace("Ü", "Ue").replace("ß", "ss")
    // Übrige Akzente abstreifen: „é“ → „e“.
    val ohneAkzente = java.text.Normalizer.normalize(umschrieben, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
    return ohneAkzente.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').ifEmpty { "Vertrag" }
}

private const val SESSION_COOKIE = "session"

/**
 * Alle Routen in [routen] antworten ohne gültige Session mit 401. Wie Ktors `authenticate` hängt der Schutz an einem
 * eigenen Knoten im Routing-Baum statt an einem Vergleich des Pfads, damit Umwege wie `//api/vertraege` nicht vorbeiführen.
 */
private fun Route.nurMitSession(zugang: Zugang, routen: Route.() -> Unit) {
    createChild(NurMitSessionSelektor).apply {
        install(SessionPflicht) { this.zugang = zugang }
        routen()
    }
}

private object NurMitSessionSelektor : RouteSelector() {
    override suspend fun evaluate(context: RoutingResolveContext, segmentIndex: Int) = RouteSelectorEvaluation.Transparent
    override fun toString() = "(nur mit Session)"
}

private class SessionPflichtKonfiguration {
    lateinit var zugang: Zugang
}

private val SessionPflicht = createRouteScopedPlugin("SessionPflicht", ::SessionPflichtKonfiguration) {
    val zugang = pluginConfig.zugang
    onCall { call ->
        val session = call.request.cookies[SESSION_COOKIE]
        if (session == null || !zugang.istGueltig(session)) {
            call.respond(HttpStatusCode.Unauthorized, Fehler("Bitte zuerst anmelden."))
        }
    }
}

/**
 * Setzt das Session-Cookie von Hand: Ktor lehnt Secure-Cookies ab, wenn die Verbindung zur App kein HTTPS ist,
 * hinter Caddy (TLS endet dort) ist sie das aber nie.
 */
private fun ApplicationCall.sessionCookieSetzen(wert: String, maxAge: Long) {
    response.headers.append(HttpHeaders.SetCookie, "$SESSION_COOKIE=$wert; Max-Age=$maxAge; Path=/; HttpOnly; Secure; SameSite=Strict")
}

private fun wartezeit(sekunden: Long): String {
    val minuten = (sekunden + 59) / 60
    return if (minuten == 1L) "1 Minute" else "$minuten Minuten"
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
