package ch.waechter.http

import ch.waechter.benachrichtigung.Benachrichtigung
import ch.waechter.benachrichtigung.Benachrichtigungskanaele
import ch.waechter.benachrichtigung.Benachrichtigungskanal
import ch.waechter.fachschicht.Empfaenger
import ch.waechter.persistenz.Datenbank
import com.atlassian.oai.validator.OpenApiInteractionValidator
import com.atlassian.oai.validator.report.LevelResolver
import com.atlassian.oai.validator.report.ValidationReport
import com.atlassian.oai.validator.model.Request
import com.atlassian.oai.validator.model.SimpleRequest
import com.atlassian.oai.validator.model.SimpleResponse
import io.ktor.client.HttpClient
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.parseServerSetCookieHeader
import io.ktor.client.request.header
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
import kotlinx.serialization.json.jsonPrimitive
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

/** Ein Benachrichtigungskanal, der nur aufzeichnet, was er verschicken soll. Mit [fehlschlagen] scheitert jeder Versand. */
class AufzeichnenderBenachrichtigungskanal : Benachrichtigungskanal {
    data class Versand(val benachrichtigung: Benachrichtigung, val empfaenger: Empfaenger)

    val empfangen = mutableListOf<Versand>()
    var fehlschlagen = false

    override suspend fun senden(benachrichtigung: Benachrichtigung, empfaenger: Empfaenger) {
        if (fehlschlagen) error("Testfehler")
        empfangen += Versand(benachrichtigung, empfaenger)
    }
}

class Antwort(val status: HttpStatusCode, val text: String, val location: String?, val kopfzeilen: io.ktor.http.Headers, val rohdaten: ByteArray) {
    fun json(): JsonElement = Json.parseToJsonElement(text)
    fun objekt(): JsonObject = json().jsonObject
}

class WaechterTest(
    val uhr: StellbareUhr,
    val email: AufzeichnenderBenachrichtigungskanal,
    val push: AufzeichnenderBenachrichtigungskanal,
    private val client: HttpClient,
    private val datenbankpfad: java.nio.file.Path,
    var totpGeheimnis: String,
    private val lauf: Benachrichtigungslauf,
) {
    /** Stösst den täglichen Benachrichtigungslauf an, wie es der Zeitplan beim Start und zur Versandzeit tut. */
    suspend fun benachrichtigungenVersenden() = lauf.versenden()

    /** Setzt den Anbieter direkt in der Datenbank, an der Prüfung vorbei: so, wie Verträge von vor der Webseiten-Regel aussehen. */
    fun anbieterVonFrueher(id: String, anbieter: String) {
        val vertraege = Datenbank(datenbankpfad).vertraege
        check(vertraege.ersetzen(vertraege.finden(id)!!.copy(anbieter = anbieter)))
    }

    /** Der Wert des Session-Cookies, wie ihn ein Browser speichern und mitschicken würde. */
    var session: String? = null

    /** Der Code, den die Authenticator-App gerade anzeigen würde. */
    fun aktuellerCode(): String = Totp.code(totpGeheimnis, uhr.now())

    suspend fun anmelden(passwort: String = TEST_PASSWORT, code: String = aktuellerCode()): Antwort =
        post("/session", buildJsonObject { put("passwort", passwort); put("code", code) })

    /** Wie das CLI-Subkommando setup-totp: ein neues TOTP-Geheimnis, das alte gilt nicht mehr. */
    fun totpNeuEinrichten() {
        totpGeheimnis = totpEinrichten(datenbankpfad)
    }

    suspend fun get(pfad: String): Antwort = senden(HttpMethod.Get, pfad)
    /** GET mit Accept-Kopfzeile, etwa für Content-Negotiation zwischen PDF und Text. */
    suspend fun get(pfad: String, accept: String): Antwort = senden(HttpMethod.Get, pfad, accept = accept)
    suspend fun post(pfad: String, inhalt: JsonElement): Antwort = senden(HttpMethod.Post, pfad, inhalt.toString())
    suspend fun put(pfad: String, inhalt: JsonElement): Antwort = senden(HttpMethod.Put, pfad, inhalt.toString())
    suspend fun post(pfad: String, rohtext: String): Antwort = senden(HttpMethod.Post, pfad, rohtext)
    suspend fun delete(pfad: String): Antwort = senden(HttpMethod.Delete, pfad)

    /** Ruft eine rohe URL auf, ohne /api davor und ohne Prüfung gegen die Spec: für Pfade, die es dort nicht gibt. */
    suspend fun rohAbrufen(pfad: String): HttpStatusCode = client.request("http://localhost$pfad") {
        session?.let { header(HttpHeaders.Cookie, "session=$it") }
    }.status

    private suspend fun senden(methode: HttpMethod, pfad: String, inhalt: String? = null, accept: String? = null): Antwort {
        val url = "/api$pfad"
        val antwort = client.request(url) {
            method = methode
            session?.let { header(HttpHeaders.Cookie, "session=$it") }
            accept?.let { header(HttpHeaders.Accept, it) }
            if (inhalt != null) {
                contentType(ContentType.Application.Json)
                setBody(inhalt)
            }
        }
        val rohdaten = antwort.bodyAsBytes()
        val text = rohdaten.decodeToString()
        gegenSpecPruefen(methode, url, antwort.status, antwort.headers["Content-Type"], text)
        antwort.headers.getAll(HttpHeaders.SetCookie).orEmpty().map(::parseServerSetCookieHeader).filter { it.name == "session" }.forEach {
            session = it.value.takeIf { wert -> wert.isNotEmpty() && it.maxAge != 0 }
        }
        return Antwort(antwort.status, text, antwort.headers["Location"], antwort.headers, rohdaten)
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

const val TEST_PASSWORT = "korrekt Pferd Batterie Heftklammer"

/** Argon2id-Hash von [TEST_PASSWORT], mit kleinen Kosten, damit die Tests schnell bleiben. */
private val testPasswortHash: String by lazy {
    com.password4j.Password.hash(TEST_PASSWORT).with(com.password4j.Argon2Function.getInstance(1024, 1, 1, 32, com.password4j.types.Argon2.ID)).result
}

/**
 * Startet die App im selben Prozess, mit frischer SQLite-Datei, steuerbarer Uhr und eingerichtetem TOTP-Geheimnis.
 * Mit [angemeldet] meldet sich der Test zuerst an; die Tests der Anmeldung selbst schalten das ab.
 */
@OptIn(kotlin.io.path.ExperimentalPathApi::class)
fun waechterTest(
    jetzt: Instant = Instant.parse("2026-11-29T08:00:00Z"),
    angemeldet: Boolean = true,
    block: suspend WaechterTest.() -> Unit,
) {
    val verzeichnis = Files.createTempDirectory("waechter-test")
    try {
        val uhr = StellbareUhr(jetzt)
        val email = AufzeichnenderBenachrichtigungskanal()
        val push = AufzeichnenderBenachrichtigungskanal()
        val datenbankpfad = verzeichnis.resolve("waechter.db")
        val totpGeheimnis = totpEinrichten(datenbankpfad)
        lateinit var lauf: Benachrichtigungslauf
        testApplication {
            application {
                lauf = vertragsWaechter(
                    Abhaengigkeiten(
                        uhr = uhr,
                        datenbankpfad = datenbankpfad,
                        benachrichtigungskanaele = Benachrichtigungskanaele(email = email, push = push),
                        passwortHash = testPasswortHash,
                        appUrl = "https://waechter.test",
                        zeitplanStarten = false,
                    ),
                )
            }
            startApplication()
            val test = WaechterTest(uhr, email, push, client, datenbankpfad, totpGeheimnis, lauf)
            if (angemeldet) {
                val antwort = test.anmelden()
                check(antwort.status == HttpStatusCode.NoContent) { "Anmeldung im Testaufbau fehlgeschlagen: ${antwort.status} ${antwort.text}" }
            }
            test.block()
        }
    } finally {
        verzeichnis.deleteRecursively()
    }
}

/** Ein Textfeld einer JSON-Antwort. */
fun JsonObject.text(feld: String): String = getValue(feld).jsonPrimitive.content

/** Eine gültige Subscription, die einzelne Tests gezielt abwandeln. */
fun subscription(
    name: String = "Netflix",
    anbieter: String = "https://www.netflix.com",
    betrag: Number = 18.90,
    zahlungsintervall: String = "MONATLICH",
    notiz: String? = null,
    vertragsbeginn: String = "2021-03-12",
    waehrung: String? = null,
): JsonObject = buildJsonObject {
    put("name", name)
    put("anbieter", anbieter)
    if (notiz != null) put("notiz", notiz)
    put("vertragsbeginn", vertragsbeginn)
    put("betrag", betrag)
    if (waehrung != null) put("waehrung", waehrung)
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
    waehrung: String? = null,
): JsonObject = buildJsonObject {
    put("name", "Fitnesspark")
    put("anbieter", "https://www.fitnesspark.ch")
    put("vertragsbeginn", vertragsbeginn)
    put("betrag", betrag)
    if (waehrung != null) put("waehrung", waehrung)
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
    put("anbieter", "https://www.boulderhalle.ch")
    put("vertragsbeginn", vertragsbeginn)
    put("betrag", betrag)
    put("zahlungsintervall", zahlungsintervall)
    putJsonObject("laufzeitmodell") {
        put("art", "BEFRISTET")
        put("laufzeitMonate", laufzeitMonate)
    }
}
