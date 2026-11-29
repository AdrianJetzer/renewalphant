package ch.waechter.http

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

private fun JsonObject.text(feld: String) = getValue(feld).jsonPrimitive.content

/** Eine Frist oder ein Ereignis kompakt: „Name · ART · Datum · Tage · dringend?“. */
private fun JsonObject.kurz() =
    listOf(text("name"), text("art"), text("datum"), text("tage"), if (text("dringend") == "true") "dringend" else "ruhig")
        .joinToString(" · ")

private fun JsonObject.liste(feld: String) = getValue(feld).jsonArray.map { it.jsonObject.kurz() }

class UebersichtTest {
    @Test
    fun `an einem dringenden Tag steht der nahe Kündigungsstichtag zuoberst und ist dringend`() =
        waechterTest(jetzt = Instant.parse("2026-09-27T08:00:00Z")) {
            val fitnesspark = post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13")).objekt().text("id")
            post("/vertraege", befristet(vertragsbeginn = "2025-12-21"))
            post("/vertraege", subscription())

            val antwort = get("/uebersicht")

            assertEquals(HttpStatusCode.OK, antwort.status, antwort.text)
            val uebersicht = antwort.objekt()
            assertEquals(
                listOf(
                    "Fitnesspark · KUENDIGUNGSSTICHTAG · 2026-10-13 · 16 · dringend",
                    "Boulderhalle Jahreskarte · LAUFZEITENDE · 2026-12-21 · 85 · ruhig",
                ),
                uebersicht.liste("fristen"),
            )
            val naechste = uebersicht.getValue("fristen").jsonArray[0].jsonObject
            assertEquals(fitnesspark, naechste.text("vertragId"))
            val verlaengerung = naechste.getValue("verlaengerung").jsonObject
            assertEquals("2028-01-13", verlaengerung.text("bis"))
            assertEquals("1068.00", verlaengerung.text("kosten"))
            assertEquals(JsonNull, uebersicht.getValue("fristen").jsonArray[1].jsonObject["verlaengerung"])

            assertEquals(uebersicht.liste("fristen"), uebersicht.liste("ereignisse"))

            val kosten = uebersicht.getValue("kosten").jsonObject
            assertEquals("157.07", kosten.text("monat"))
            assertEquals("1884.84", kosten.text("jahr"))
            assertEquals("18.90", kosten.text("subscriptions"))
            assertEquals("138.17", kosten.text("laufzeitvertraege"))
            assertEquals("3", kosten.text("anzahlAktiv"))
        }

    @Test
    fun `an einem ruhigen Tag ist keine Frist dringend`() =
        waechterTest(jetzt = Instant.parse("2026-05-27T08:00:00Z")) {
            post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13"))
            post("/vertraege", befristet(vertragsbeginn = "2025-12-21"))

            val uebersicht = get("/uebersicht").objekt()

            assertEquals(
                listOf(
                    "Fitnesspark · KUENDIGUNGSSTICHTAG · 2026-10-13 · 139 · ruhig",
                    "Boulderhalle Jahreskarte · LAUFZEITENDE · 2026-12-21 · 208 · ruhig",
                ),
                uebersicht.liste("fristen"),
            )
        }

    @Test
    fun `dringend ist eine Frist innerhalb der Vorlaufzeit von 30 Tagen, den Tag der Frist eingeschlossen`() {
        // Kündigungsstichtag 13.10.2026
        val faelle = mapOf("2026-09-12" to "31 · ruhig", "2026-09-13" to "30 · dringend", "2026-10-13" to "0 · dringend")
        for ((tag, erwartet) in faelle) {
            waechterTest(jetzt = Instant.parse("${tag}T08:00:00Z")) {
                post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13"))
                assertEquals(listOf("Fitnesspark · KUENDIGUNGSSTICHTAG · 2026-10-13 · $erwartet"), get("/uebersicht").objekt().liste("fristen"), tag)
            }
        }
    }

    @Test
    fun `ein Kündigungstermin ist ein Ereignis, aber keine Frist`() =
        waechterTest(jetzt = Instant.parse("2026-10-01T08:00:00Z")) {
            val id = post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13")).objekt().text("id")
            post("/vertraege/$id/kuendigung", rohtext = "")

            val uebersicht = get("/uebersicht").objekt()

            assertEquals(emptyList(), uebersicht.liste("fristen"))
            assertEquals(listOf("Fitnesspark · KUENDIGUNGSTERMIN · 2027-01-13 · 104 · ruhig"), uebersicht.liste("ereignisse"))
            val kosten = uebersicht.getValue("kosten").jsonObject
            assertEquals("89.00", kosten.text("monat"))
            assertEquals("0", kosten.text("anzahlAktiv"))
        }

    @Test
    fun `der Zeitstrahl reicht 12 Monate weit, die Fristen weiter`() =
        waechterTest(jetzt = Instant.parse("2026-01-13T08:00:00Z")) {
            post("/vertraege", befristet(vertragsbeginn = "2026-01-13", laufzeitMonate = 12)) // Laufzeitende 13.01.2027: genau in 12 Monaten
            post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13", laufzeitMonate = 24, kuendigungsfrist = 11)) // Kündigungsstichtag 13.02.2027

            val uebersicht = get("/uebersicht").objekt()

            assertEquals(
                listOf(
                    "Boulderhalle Jahreskarte · LAUFZEITENDE · 2027-01-13 · 365 · ruhig",
                    "Fitnesspark · KUENDIGUNGSSTICHTAG · 2027-02-13 · 396 · ruhig",
                ),
                uebersicht.liste("fristen"),
            )
            assertEquals(listOf("Boulderhalle Jahreskarte · LAUFZEITENDE · 2027-01-13 · 365 · ruhig"), uebersicht.liste("ereignisse"))
        }

    @Test
    fun `beendete Verträge kommen in der Übersicht nicht vor`() =
        waechterTest(jetzt = Instant.parse("2027-01-01T08:00:00Z")) {
            post("/vertraege", befristet(vertragsbeginn = "2025-12-21")) // Laufzeitende 21.12.2026

            val uebersicht = get("/uebersicht").objekt()

            assertEquals(emptyList(), uebersicht.liste("fristen"))
            assertEquals(emptyList(), uebersicht.liste("ereignisse"))
            assertEquals("0.00", uebersicht.getValue("kosten").jsonObject.text("monat"))
        }

    @Test
    fun `die Verlängerung wird ab dem Vertragsbeginn gerechnet, damit Monatsenden nicht abdriften`() =
        waechterTest(jetzt = Instant.parse("2026-02-20T08:00:00Z")) {
            // Laufzeitende 28.02.2026, Kündigungsstichtag 21.02.2026; verlängert um einen Monat bis 31.03., nicht 28.03.
            post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-31", laufzeitMonate = 1, kuendigungsfrist = 1, einheit = "WOCHEN", verlaengerungsperiodeMonate = 1))

            val frist = get("/uebersicht").objekt().getValue("fristen").jsonArray[0].jsonObject

            assertEquals("2026-02-21", frist.text("datum"))
            assertEquals("2026-03-31", frist.getValue("verlaengerung").jsonObject.text("bis"))
        }
}
