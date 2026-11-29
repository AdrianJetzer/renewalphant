package ch.waechter.http

import ch.waechter.benachrichtigung.Benachrichtigung
import ch.waechter.benachrichtigung.Benachrichtigungskanaele
import ch.waechter.benachrichtigung.Benachrichtigungskanal
import com.atlassian.oai.validator.OpenApiInteractionValidator
import com.atlassian.oai.validator.report.LevelResolver
import com.atlassian.oai.validator.report.ValidationReport
import com.atlassian.oai.validator.model.Request
import com.atlassian.oai.validator.model.SimpleRequest
import com.atlassian.oai.validator.model.SimpleResponse
import io.ktor.client.HttpClient
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.jsonObject
import java.nio.file.Files
import kotlin.io.path.deleteRecursively
import kotlin.test.fail
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

/** Eine Uhr, die nur weiterläuft, wenn der Test sie vorstellt. */
class StellbareUhr(var jetzt: Instant) : Clock {
    override fun now(): Instant = jetzt
    fun vorstellen(dauer: Duration) {
        jetzt += dauer
    }
}

/** Ein Benachrichtigungskanal, der nur aufzeichnet, was er verschicken soll. */
class AufzeichnenderBenachrichtigungskanal : Benachrichtigungskanal {
    val empfangen = mutableListOf<Benachrichtigung>()
    override suspend fun senden(benachrichtigung: Benachrichtigung) {
        empfangen += benachrichtigung
    }
}

class Antwort(val status: HttpStatusCode, val text: String, val location: String?) {
    fun json(): JsonElement = Json.parseToJsonElement(text)
    fun objekt(): JsonObject = json().jsonObject
}

class WaechterTest(
    val uhr: StellbareUhr,
    val email: AufzeichnenderBenachrichtigungskanal,
    val push: AufzeichnenderBenachrichtigungskanal,
    private val client: HttpClient,
) {
    suspend fun get(pfad: String): Antwort = senden(HttpMethod.Get, pfad)
    suspend fun post(pfad: String, inhalt: JsonElement): Antwort = senden(HttpMethod.Post, pfad, inhalt.toString())
    suspend fun put(pfad: String, inhalt: JsonElement): Antwort = senden(HttpMethod.Put, pfad, inhalt.toString())
    suspend fun post(pfad: String, rohtext: String): Antwort = senden(HttpMethod.Post, pfad, rohtext)
    suspend fun delete(pfad: String): Antwort = senden(HttpMethod.Delete, pfad)

    private suspend fun senden(methode: HttpMethod, pfad: String, inhalt: String? = null): Antwort {
        val url = "/api$pfad"
        val antwort = client.request(url) {
            method = methode
            if (inhalt != null) {
                contentType(ContentType.Application.Json)
                setBody(inhalt)
            }
        }
        val text = antwort.bodyAsText()
        gegenSpecPruefen(methode, url, antwort.status, antwort.headers["Content-Type"], text)
        return Antwort(antwort.status, text, antwort.headers["Location"])
    }
}

private val validator: OpenApiInteractionValidator by lazy {
    val spec = System.getProperty("openapi.spec") ?: error("Systemeigenschaft openapi.spec fehlt")
    OpenApiInteractionValidator.createForSpecificationUrl(java.io.File(spec).toURI().toString())
        // Geprüft wird jede Antwort. Anfragen nicht, weil Tests absichtlich ungültige Eingaben schicken.
        .withLevelResolver(LevelResolver.create().withLevel("validation.request", ValidationReport.Level.IGNORE).build())
        .build()
}

/** Contract-Test (ADR-0001): Jede Antwort muss der openapi.yaml entsprechen. */
private fun gegenSpecPruefen(methode: HttpMethod, url: String, status: HttpStatusCode, contentType: String?, text: String) {
    val pfad = url.substringBefore('?')
    val abfrage = url.substringAfter('?', "").split('&').filter { it.isNotEmpty() }.map { it.substringBefore('=') to it.substringAfter('=') }
    val request = SimpleRequest.Builder(Request.Method.valueOf(methode.value), pfad)
        .apply { abfrage.groupBy({ it.first }, { it.second }).forEach { (name, werte) -> withQueryParam(name, werte) } }
        .build()
    val response = SimpleResponse.Builder.status(status.value)
        .apply { if (contentType != null) withContentType(contentType) }
        .withBody(text)
        .build()
    val bericht = validator.validate(request, response)
    if (bericht.hasErrors()) {
        fail("Antwort auf ${methode.value} $url verletzt die openapi.yaml:\n$bericht\nAntwort: $text")
    }
}

/** Startet die App im selben Prozess, mit frischer SQLite-Datei und steuerbarer Uhr. */
@OptIn(kotlin.io.path.ExperimentalPathApi::class)
fun waechterTest(
    jetzt: Instant = Instant.parse("2026-11-29T08:00:00Z"),
    block: suspend WaechterTest.() -> Unit,
) {
    val verzeichnis = Files.createTempDirectory("waechter-test")
    try {
        val uhr = StellbareUhr(jetzt)
        val email = AufzeichnenderBenachrichtigungskanal()
        val push = AufzeichnenderBenachrichtigungskanal()
        testApplication {
            application {
                vertragsWaechter(
                    Abhaengigkeiten(
                        uhr = uhr,
                        datenbankpfad = verzeichnis.resolve("waechter.db"),
                        benachrichtigungskanaele = Benachrichtigungskanaele(email = email, push = push),
                    ),
                )
            }
            WaechterTest(uhr, email, push, client).block()
        }
    } finally {
        verzeichnis.deleteRecursively()
    }
}

/** Eine gültige Subscription, die einzelne Tests gezielt abwandeln. */
fun subscription(
    name: String = "Netflix",
    anbieter: String = "Netflix",
    betrag: Number = 18.90,
    zahlungsintervall: String = "MONATLICH",
    notiz: String? = null,
): JsonObject = buildJsonObject {
    put("name", name)
    put("anbieter", anbieter)
    if (notiz != null) put("notiz", notiz)
    put("vertragsbeginn", "2021-03-12")
    put("betrag", betrag)
    put("zahlungsintervall", zahlungsintervall)
    putJsonObject("laufzeitmodell") { put("art", "JEDERZEIT_KUENDBAR") }
}

/** Ein gültiger Vertrag mit automatischer Verlängerung (Kündigungsfrist in Monaten, sofern nicht anders angegeben). */
fun automatischeVerlaengerung(
    vertragsbeginn: String = "2026-01-13",
    laufzeitMonate: Int = 12,
    kuendigungsfrist: Int = 3,
    einheit: String = "MONATE",
    verlaengerungsperiodeMonate: Int = 12,
    betrag: Number = 89,
    zahlungsintervall: String = "MONATLICH",
): JsonObject = buildJsonObject {
    put("name", "Fitnesspark")
    put("anbieter", "Fitnesspark Zürich")
    put("vertragsbeginn", vertragsbeginn)
    put("betrag", betrag)
    put("zahlungsintervall", zahlungsintervall)
    putJsonObject("laufzeitmodell") {
        put("art", "AUTOMATISCHE_VERLAENGERUNG")
        put("laufzeitMonate", laufzeitMonate)
        putJsonObject("kuendigungsfrist") {
            put("menge", kuendigungsfrist)
            put("einheit", einheit)
        }
        put("verlaengerungsperiodeMonate", verlaengerungsperiodeMonate)
    }
}

/** Ein gültiger befristeter Vertrag. */
fun befristet(
    vertragsbeginn: String = "2025-12-21",
    laufzeitMonate: Int = 12,
    betrag: Number = 590,
    zahlungsintervall: String = "EINMALIG",
): JsonObject = buildJsonObject {
    put("name", "Boulderhalle Jahreskarte")
    put("anbieter", "Boulderhalle Zürich")
    put("vertragsbeginn", vertragsbeginn)
    put("betrag", betrag)
    put("zahlungsintervall", zahlungsintervall)
    putJsonObject("laufzeitmodell") {
        put("art", "BEFRISTET")
        put("laufzeitMonate", laufzeitMonate)
    }
}
