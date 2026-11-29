package ch.waechter.http

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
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
}
