package ch.waechter.http

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

private fun JsonObject.ohne(feld: String) = JsonObject(this - feld)
private fun JsonObject.mit(feld: String, wert: JsonElement) = JsonObject(this + (feld to wert))

class ValidierungTest {
    private suspend fun WaechterTest.fehlerBeimErfassen(eingabe: JsonObject): Map<String, String> {
        val antwort = post("/vertraege", eingabe)
        assertEquals(HttpStatusCode.UnprocessableEntity, antwort.status, antwort.text)
        return antwort.objekt().getValue("fehler").jsonObject.mapValues { (it.value as JsonPrimitive).content }
    }

    @Test
    fun `ohne Namen wird ein Vertrag nicht erfasst`() = waechterTest {
        assertEquals(mapOf("name" to "Bitte einen Namen angeben."), fehlerBeimErfassen(subscription().ohne("name")))
        assertEquals(mapOf("name" to "Bitte einen Namen angeben."), fehlerBeimErfassen(subscription(name = "  ")))
    }

    @Test
    fun `der Betrag muss grösser als 0 sein`() = waechterTest {
        assertEquals(mapOf("betrag" to "Der Betrag muss grösser als 0 sein."), fehlerBeimErfassen(subscription(betrag = 0)))
        assertEquals(mapOf("betrag" to "Der Betrag muss grösser als 0 sein."), fehlerBeimErfassen(subscription(betrag = -5)))
    }

    @Test
    fun `der Betrag hat höchstens zwei Nachkommastellen`() = waechterTest {
        assertEquals(
            mapOf("betrag" to "Der Betrag darf höchstens zwei Nachkommastellen haben."),
            fehlerBeimErfassen(subscription(betrag = 9.999)),
        )
    }

    @Test
    fun `der Betrag darf nicht unsinnig gross sein`() = waechterTest {
        assertEquals(
            mapOf("betrag" to "Der Betrag darf höchstens CHF 1'000'000.00 sein."),
            fehlerBeimErfassen(subscription(betrag = 1e20)),
        )
    }

    @Test
    fun `fachliche Fehler werden auch gemeldet, wenn andere Angaben fehlen`() = waechterTest {
        assertEquals(
            mapOf(
                "name" to "Bitte einen Namen angeben.",
                "betrag" to "Der Betrag muss grösser als 0 sein.",
                "zahlungsintervall" to "„Einmalig“ gibt es nur bei befristeten Verträgen.",
            ),
            fehlerBeimErfassen(subscription(betrag = 0, zahlungsintervall = "EINMALIG").ohne("name")),
        )
    }

    @Test
    fun `eine Subscription kann nicht einmalig bezahlt werden`() = waechterTest {
        assertEquals(
            mapOf("zahlungsintervall" to "„Einmalig“ gibt es nur bei befristeten Verträgen."),
            fehlerBeimErfassen(subscription(zahlungsintervall = "EINMALIG")),
        )
    }

    @Test
    fun `jedes ungültige Feld bekommt seine eigene Meldung`() = waechterTest {
        val eingabe = subscription()
            .ohne("anbieter")
            .mit("vertragsbeginn", JsonPrimitive("31.02.2026"))
            .mit("betrag", JsonPrimitive("viel"))
            .mit("zahlungsintervall", JsonPrimitive("WOECHENTLICH"))
            .mit("laufzeitmodell", buildJsonObject {})

        assertEquals(
            mapOf(
                "anbieter" to "Bitte einen Anbieter angeben.",
                "vertragsbeginn" to "Der Vertragsbeginn ist kein gültiges Datum.",
                "betrag" to "Der Betrag muss eine Zahl sein.",
                "zahlungsintervall" to "Dieses Zahlungsintervall gibt es nicht.",
                "laufzeitmodell.art" to "Bitte ein Laufzeitmodell wählen.",
            ),
            fehlerBeimErfassen(eingabe),
        )
    }

    @Test
    fun `auch beim Bearbeiten werden ungültige Angaben abgelehnt`() = waechterTest {
        val id = (post("/vertraege", subscription()).objekt().getValue("id") as JsonPrimitive).content

        val antwort = put("/vertraege/$id", subscription(betrag = 0))

        assertEquals(HttpStatusCode.UnprocessableEntity, antwort.status)
        assertEquals("18.90", (get("/vertraege/$id").objekt().getValue("betrag") as JsonPrimitive).content)
    }

    @Test
    fun `eine unlesbare Anfrage wird abgelehnt`() = waechterTest {
        assertEquals(HttpStatusCode.BadRequest, post("/vertraege", "{ kein json").status)
        assertEquals(HttpStatusCode.BadRequest, post("/vertraege", "[]").status)
    }

    @Test
    fun `einmalig gibt es nur bei befristeten Verträgen`() = waechterTest {
        assertEquals(
            mapOf("zahlungsintervall" to "„Einmalig“ gibt es nur bei befristeten Verträgen."),
            fehlerBeimErfassen(automatischeVerlaengerung(zahlungsintervall = "EINMALIG")),
        )
        assertEquals(HttpStatusCode.Created, post("/vertraege", befristet(zahlungsintervall = "EINMALIG")).status)
    }

    @Test
    fun `die Laufzeit muss grösser als 0 sein`() = waechterTest {
        assertEquals(
            mapOf("laufzeitmodell.laufzeitMonate" to "Die Laufzeit muss grösser als 0 sein."),
            fehlerBeimErfassen(befristet(laufzeitMonate = 0)),
        )
    }

    @Test
    fun `Kündigungsfrist und Verlängerungsperiode gibt es nur bei automatischer Verlängerung`() = waechterTest {
        val laufzeitmodell = automatischeVerlaengerung().getValue("laufzeitmodell").jsonObject
        val befristetMitFrist = befristet().mit(
            "laufzeitmodell",
            JsonObject(laufzeitmodell + ("art" to JsonPrimitive("BEFRISTET"))),
        )

        assertEquals(
            mapOf(
                "laufzeitmodell.kuendigungsfrist" to "Eine Kündigungsfrist gibt es nur bei automatischer Verlängerung.",
                "laufzeitmodell.verlaengerungsperiodeMonate" to "Eine Verlängerungsperiode gibt es nur bei automatischer Verlängerung.",
            ),
            fehlerBeimErfassen(befristetMitFrist),
        )
    }

    @Test
    fun `eine Subscription hat keine Laufzeit und keine Kündigungsfrist`() = waechterTest {
        val laufzeitmodell = automatischeVerlaengerung().getValue("laufzeitmodell").jsonObject
        val subscriptionMitFrist = subscription().mit(
            "laufzeitmodell",
            JsonObject(laufzeitmodell + ("art" to JsonPrimitive("JEDERZEIT_KUENDBAR"))),
        )

        assertEquals(
            mapOf(
                "laufzeitmodell.laufzeitMonate" to "Eine Laufzeit gibt es nur bei Laufzeitverträgen.",
                "laufzeitmodell.kuendigungsfrist" to "Eine Kündigungsfrist gibt es nur bei automatischer Verlängerung.",
                "laufzeitmodell.verlaengerungsperiodeMonate" to "Eine Verlängerungsperiode gibt es nur bei automatischer Verlängerung.",
            ),
            fehlerBeimErfassen(subscriptionMitFrist),
        )
    }

    @Test
    fun `bei automatischer Verlängerung fehlen Kündigungsfrist und Verlängerungsperiode nicht`() = waechterTest {
        val ohneAngaben = befristet(zahlungsintervall = "MONATLICH").mit(
            "laufzeitmodell",
            buildJsonObject {
                put("art", "AUTOMATISCHE_VERLAENGERUNG")
                put("laufzeitMonate", 12)
                putJsonObject("kuendigungsfrist") { put("menge", 0) }
            },
        )

        assertEquals(
            mapOf(
                "laufzeitmodell.kuendigungsfrist.menge" to "Die Kündigungsfrist muss grösser als 0 sein.",
                "laufzeitmodell.kuendigungsfrist.einheit" to "Bitte Wochen oder Monate wählen.",
                "laufzeitmodell.verlaengerungsperiodeMonate" to "Bitte eine Verlängerungsperiode angeben.",
            ),
            fehlerBeimErfassen(ohneAngaben),
        )
    }

    @Test
    fun `der Vertragsbeginn liegt in einem plausiblen Bereich`() = waechterTest {
        val meldung = mapOf("vertragsbeginn" to "Der Vertragsbeginn muss zwischen 1900 und 2100 liegen.")
        assertEquals(meldung, fehlerBeimErfassen(automatischeVerlaengerung(vertragsbeginn = "+999999-01-01")))
        assertEquals(meldung, fehlerBeimErfassen(subscription().mit("vertragsbeginn", JsonPrimitive("1899-12-31"))))
    }
}
