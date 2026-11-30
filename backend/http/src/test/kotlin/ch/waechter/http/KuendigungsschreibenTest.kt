package ch.waechter.http

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Absenderdaten in den Einstellungen speichern. */
private suspend fun WaechterTest.absender(name: String? = "Anna Muster", anschrift: String? = "Bahnhofstrasse 1\n8001 Zürich") {
    val einstellungen = get("/einstellungen").objekt()
    val absenderdaten = buildJsonObject {
        put("name", name?.let(::JsonPrimitive) ?: JsonNull)
        put("anschrift", anschrift?.let(::JsonPrimitive) ?: JsonNull)
    }
    // Ohne E-Mail-Adresse lassen sich die Standard-Einstellungen nicht speichern (E-Mail ist der Standard-Benachrichtigungskanal).
    val benachrichtigung = einstellungen.getValue("benachrichtigung").jsonObject.let { b ->
        JsonObject(b + ("empfaenger" to buildJsonObject { put("email", JsonPrimitive("anna@example.ch")); put("ntfyTopic", JsonNull) }))
    }
    val antwort = put("/einstellungen", JsonObject(einstellungen + ("absenderdaten" to absenderdaten) + ("benachrichtigung" to benachrichtigung)))
    check(antwort.status == HttpStatusCode.OK) { antwort.text }
}

private fun JsonObject.mit(vararg felder: Pair<String, JsonElement>) = JsonObject(this + felder)

private val ADRESSE = buildJsonObject {
    put("post", JsonPrimitive("Fitnesspark Zürich AG\nKundendienst\nPostfach\n8021 Zürich"))
    put("email", JsonPrimitive("kuendigung@fitnesspark.ch"))
}

private suspend fun WaechterTest.fitnesspark(): String =
    post(
        "/vertraege",
        automatischeVerlaengerung(vertragsbeginn = "2026-01-13").mit("vertragsnummer" to JsonPrimitive("FP-4711"), "kuendigungsadresse" to ADRESSE),
    ).objekt().getValue("id").jsonPrimitive.content

class KuendigungsschreibenTest {
    @Test
    fun `das Kündigungsschreiben als Text enthält Absender, Kündigungsadresse, Datum, Vertragsnummer und den Kündigungstermin`() =
        waechterTest(jetzt = Instant.parse("2026-09-27T08:00:00Z")) {
            absender()
            val id = fitnesspark()

            val antwort = get("/vertraege/$id/kuendigungsschreiben", accept = "text/plain")

            assertEquals(HttpStatusCode.OK, antwort.status, antwort.text)
            assertTrue(antwort.kopfzeilen["Content-Type"]!!.startsWith("text/plain"))
            assertEquals(
                """
                Anna Muster
                Bahnhofstrasse 1
                8001 Zürich

                Fitnesspark Zürich AG
                Kundendienst
                Postfach
                8021 Zürich
                per E-Mail an kuendigung@fitnesspark.ch

                Zürich, 27. September 2026

                Kündigung Fitnesspark, Vertragsnummer FP-4711

                Sehr geehrte Damen und Herren

                Hiermit kündige ich meinen Vertrag «Fitnesspark» mit der Vertragsnummer FP-4711 fristgerecht zum 13.01.2027, hilfsweise zum nächstmöglichen Zeitpunkt.

                Bitte bestätigen Sie mir die Kündigung und das Vertragsende schriftlich.

                Freundliche Grüsse

                Anna Muster
                """.trimIndent(),
                antwort.text.trimEnd(),
            )
        }

    @Test
    fun `ohne Kündigungsadresse und Vertragsnummer steht die Webseite des Anbieters als Empfänger, und die Nummer fehlt`() =
        waechterTest(jetzt = Instant.parse("2026-09-27T08:00:00Z")) {
            absender()
            val id = post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13")).objekt().getValue("id").jsonPrimitive.content

            val text = get("/vertraege/$id/kuendigungsschreiben", accept = "text/plain").text

            assertContains(text, "\n\nhttps://www.fitnesspark.ch\n\nZürich, 27. September 2026")
            assertContains(text, "Kündigung Fitnesspark\n")
            assertContains(text, "Hiermit kündige ich meinen Vertrag «Fitnesspark» fristgerecht zum 13.01.2027")
            assertFalse("Vertragsnummer" in text)
        }

    @Test
    fun `ein befristeter Vertrag wird auf das Ende der Laufzeit gekündigt, ohne Frist und ohne hilfsweise`() =
        waechterTest(jetzt = Instant.parse("2026-09-27T08:00:00Z")) {
            absender(anschrift = "Bahnhofstrasse 1") // ohne PLZ und Ort: dann steht nur das Datum
            val id = post("/vertraege", befristet(vertragsbeginn = "2025-12-21")).objekt().getValue("id").jsonPrimitive.content

            val text = get("/vertraege/$id/kuendigungsschreiben", accept = "text/plain").text

            assertContains(text, "Hiermit kündige ich meinen Vertrag «Boulderhalle Jahreskarte» zum Ende der Laufzeit am 21.12.2026.")
            assertFalse("hilfsweise" in text)
            assertContains(text, "\n\n27. September 2026\n\n")
        }

    @Test
    fun `ein beendeter Vertrag lässt sich nicht mehr kündigen, auch nicht per Schreiben`() =
        waechterTest(jetzt = Instant.parse("2027-01-05T08:00:00Z")) {
            absender()
            val id = post("/vertraege", befristet(vertragsbeginn = "2025-12-21")).objekt().getValue("id").jsonPrimitive.content // beendet seit 21.12.2026

            val antwort = get("/vertraege/$id/kuendigungsschreiben", accept = "application/pdf")

            assertEquals(HttpStatusCode.Conflict, antwort.status)
            assertEquals("Ein beendeter Vertrag lässt sich nicht mehr kündigen.", antwort.objekt().getValue("meldung").jsonPrimitive.content)
        }

    @Test
    fun `Text gibt es nur, wenn er ausdrücklich lieber gewollt ist als ein PDF`() = waechterTest {
        absender()
        val id = fitnesspark()
        val faelle = mapOf(
            "text/plain" to "text/plain",
            "Text/Plain" to "text/plain",
            "application/pdf;q=0.5, text/plain" to "text/plain",
            "text/plain;q=0" to "application/pdf",
            "*/*, text/plain;q=0.9" to "application/pdf",
            "text/plain, application/pdf" to "application/pdf",
        )
        for ((accept, erwartet) in faelle) {
            val typ = get("/vertraege/$id/kuendigungsschreiben", accept = accept).kopfzeilen["Content-Type"]!!.substringBefore(';')
            assertEquals(erwartet, typ, accept)
        }
    }

    @Test
    fun `der Dateiname des PDFs besteht nur aus ASCII`() = waechterTest {
        absender()
        val id = post("/vertraege", subscription(name = "Café Straße Zürich")).objekt().getValue("id").jsonPrimitive.content

        val antwort = get("/vertraege/$id/kuendigungsschreiben", accept = "application/pdf")

        assertContains(antwort.kopfzeilen["Content-Disposition"]!!, "Kuendigung-Cafe-Strasse-Zuerich.pdf")
    }

    @Test
    fun `eine Subscription wird zum nächstmöglichen Zeitpunkt gekündigt`() = waechterTest {
        absender()
        val id = post("/vertraege", subscription()).objekt().getValue("id").jsonPrimitive.content

        val text = get("/vertraege/$id/kuendigungsschreiben", accept = "text/plain").text

        assertContains(text, "Hiermit kündige ich meinen Vertrag «Netflix» zum nächstmöglichen Zeitpunkt.")
        assertFalse("fristgerecht" in text)
    }

    @Test
    fun `ist schon ein Kündigungstermin erfasst, kündigt das Schreiben auf diesen`() =
        waechterTest(jetzt = Instant.parse("2026-09-27T08:00:00Z")) {
            absender()
            val id = post("/vertraege", subscription()).objekt().getValue("id").jsonPrimitive.content
            post("/vertraege/$id/kuendigung", buildJsonObject { put("kuendigungstermin", JsonPrimitive("2026-10-31")) })

            val text = get("/vertraege/$id/kuendigungsschreiben", accept = "text/plain").text

            assertContains(text, "Hiermit kündige ich meinen Vertrag «Netflix» fristgerecht zum 31.10.2026, hilfsweise zum nächstmöglichen Zeitpunkt.")
        }

    @Test
    fun `ohne ausdrücklichen Wunsch nach Text kommt ein PDF`() = waechterTest {
        absender()
        val id = fitnesspark()

        for (accept in listOf("application/pdf", "*/*")) {
            val antwort = get("/vertraege/$id/kuendigungsschreiben", accept = accept)

            assertEquals(HttpStatusCode.OK, antwort.status, accept)
            assertEquals("application/pdf", antwort.kopfzeilen["Content-Type"], accept)
            assertTrue(antwort.rohdaten.size > 500, "PDF hat ${antwort.rohdaten.size} Bytes")
            assertEquals("%PDF-", antwort.rohdaten.copyOfRange(0, 5).decodeToString())
            assertContains(antwort.kopfzeilen["Content-Disposition"]!!, "Kuendigung-Fitnesspark.pdf")
        }
    }

    @Test
    fun `auch Zeichen, die die PDF-Schrift nicht kennt, und lange Zeilen ergeben ein PDF`() = waechterTest {
        absender(name = "Anna Muster 🙂", anschrift = "Бахнхофштрассе 1\n8001 Zürich")
        val id = post(
            "/vertraege",
            subscription(name = "Streaming ✨ Premium").mit(
                "kuendigungsadresse" to buildJsonObject {
                    put("post", JsonNull)
                    put("email", JsonPrimitive("eine.sehr.lange.adresse.fuer.kuendigungen@kundendienst.streaming-anbieter-beispiel.ch"))
                },
            ),
        ).objekt().getValue("id").jsonPrimitive.content

        val antwort = get("/vertraege/$id/kuendigungsschreiben", accept = "application/pdf")

        assertEquals(HttpStatusCode.OK, antwort.status, antwort.text)
        assertEquals("%PDF-", antwort.rohdaten.copyOfRange(0, 5).decodeToString())
    }

    @Test
    fun `ohne Absenderdaten gibt es kein Kündigungsschreiben, sondern einen Hinweis auf die Einstellungen`() = waechterTest {
        val id = fitnesspark()

        for (accept in listOf("text/plain", "application/pdf")) {
            val antwort = get("/vertraege/$id/kuendigungsschreiben", accept = accept)
            assertEquals(HttpStatusCode.UnprocessableEntity, antwort.status, accept)
            assertEquals(
                "Für das Kündigungsschreiben fehlen deine Absenderdaten. Bitte Name und Anschrift in den Einstellungen erfassen.",
                antwort.objekt().getValue("meldung").jsonPrimitive.content,
            )
        }

        absender(anschrift = null)
        assertEquals(HttpStatusCode.UnprocessableEntity, get("/vertraege/$id/kuendigungsschreiben", accept = "text/plain").status)
    }

    @Test
    fun `für einen unbekannten Vertrag gibt es 404`() = waechterTest {
        absender()
        assertEquals(HttpStatusCode.NotFound, get("/vertraege/gibt-es-nicht/kuendigungsschreiben", accept = "text/plain").status)
    }

    @Test
    fun `Vertragsnummer und Kündigungsadresse werden gespeichert und geprüft`() = waechterTest {
        val id = fitnesspark()
        val vertrag = get("/vertraege/$id").objekt()
        assertEquals("FP-4711", vertrag.getValue("vertragsnummer").jsonPrimitive.content)
        assertEquals(ADRESSE, vertrag["kuendigungsadresse"])

        val leer = put(
            "/vertraege/$id",
            automatischeVerlaengerung(vertragsbeginn = "2026-01-13").mit(
                "vertragsnummer" to JsonPrimitive("  "),
                "kuendigungsadresse" to buildJsonObject { put("post", JsonPrimitive(" ")); put("email", JsonNull) },
            ),
        ).objekt()
        assertEquals(JsonNull, leer["vertragsnummer"])
        assertEquals(JsonNull, leer["kuendigungsadresse"])

        val ungueltig = post(
            "/vertraege",
            automatischeVerlaengerung().mit("kuendigungsadresse" to buildJsonObject { put("post", JsonNull); put("email", JsonPrimitive("kein-at")) }),
        )
        assertEquals(HttpStatusCode.UnprocessableEntity, ungueltig.status)
        assertEquals(
            "Das ist keine gültige E-Mail-Adresse.",
            ungueltig.objekt().getValue("fehler").jsonObject.getValue("kuendigungsadresse.email").jsonPrimitive.content,
        )
    }
}
