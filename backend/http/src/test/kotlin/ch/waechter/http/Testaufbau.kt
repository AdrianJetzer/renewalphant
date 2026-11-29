package ch.waechter.http

import ch.waechter.benachrichtigung.Benachrichtigung
import ch.waechter.benachrichtigung.Benachrichtigungskanaele
import ch.waechter.benachrichtigung.Benachrichtigungskanal
import com.atlassian.oai.validator.OpenApiInteractionValidator
import com.atlassian.oai.validator.model.Request
import com.atlassian.oai.validator.model.SimpleRequest
import com.atlassian.oai.validator.model.SimpleResponse
import io.ktor.client.HttpClient
import io.ktor.client.request.request
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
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

class Antwort(val status: HttpStatusCode, val text: String) {
    fun json(): JsonElement = Json.parseToJsonElement(text)
}

class WaechterTest(
    val uhr: StellbareUhr,
    val email: AufzeichnenderBenachrichtigungskanal,
    val push: AufzeichnenderBenachrichtigungskanal,
    private val client: HttpClient,
) {
    suspend fun get(pfad: String): Antwort = senden(HttpMethod.Get, pfad)

    private suspend fun senden(methode: HttpMethod, pfad: String): Antwort {
        val url = "/api$pfad"
        val antwort = client.request(url) { method = methode }
        val text = antwort.bodyAsText()
        gegenSpecPruefen(methode, url, antwort.status, antwort.headers["Content-Type"], text)
        return Antwort(antwort.status, text)
    }
}

private val validator: OpenApiInteractionValidator by lazy {
    val spec = System.getProperty("openapi.spec") ?: error("Systemeigenschaft openapi.spec fehlt")
    OpenApiInteractionValidator.createForSpecificationUrl(java.io.File(spec).toURI().toString()).build()
}

/** Contract-Test (ADR-0001): Jede Antwort muss der openapi.yaml entsprechen. */
private fun gegenSpecPruefen(methode: HttpMethod, url: String, status: HttpStatusCode, contentType: String?, text: String) {
    val request = SimpleRequest.Builder(Request.Method.valueOf(methode.value), url).build()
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
