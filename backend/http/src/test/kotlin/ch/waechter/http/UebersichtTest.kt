package ch.waechter.http

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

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

            // Auf dem Zeitstrahl kommen das Laufzeitende bei automatischer Verlängerung und die nächste Zahlung der Subscription
            // (Vertragsbeginn 12.03.2021, monatlich) dazu; beides sind keine Fristen.
            assertEquals(
                listOf(
                    "Netflix · NAECHSTE_ZAHLUNG · 2026-10-12 · 15 · ruhig",
                    "Fitnesspark · KUENDIGUNGSSTICHTAG · 2026-10-13 · 16 · dringend",
                    "Boulderhalle Jahreskarte · LAUFZEITENDE · 2026-12-21 · 85 · ruhig",
                    "Fitnesspark · LAUFZEITENDE_MIT_VERLAENGERUNG · 2027-01-13 · 108 · ruhig",
                ),
                uebersicht.liste("ereignisse"),
            )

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
    fun `nach dem verpassten Kündigungsstichtag zeigt der Zeitstrahl das bevorstehende Laufzeitende und den nächsten Stichtag`() =
        waechterTest(jetzt = Instant.parse("2026-12-20T08:00:00Z")) {
            // Kündigungsstichtag 13.10.2026 verpasst: Der Vertrag verlängert sich am 13.01.2027, kündbar bis 13.10.2027.
            post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13"))

            val uebersicht = get("/uebersicht").objekt()

            // Das Laufzeitende ist keine Frist und darum nie dringend, auch innerhalb der Vorlaufzeit.
            assertEquals(
                listOf(
                    "Fitnesspark · LAUFZEITENDE_MIT_VERLAENGERUNG · 2027-01-13 · 24 · ruhig",
                    "Fitnesspark · KUENDIGUNGSSTICHTAG · 2027-10-13 · 297 · ruhig",
                ),
                uebersicht.liste("ereignisse"),
            )
            assertEquals(listOf("Fitnesspark · KUENDIGUNGSSTICHTAG · 2027-10-13 · 297 · ruhig"), uebersicht.liste("fristen"))
        }

    @Test
    fun `ist die Kündigungsfrist länger als die Verlängerungsperiode, ist das nächste Laufzeitende das früheste noch bevorstehende`() =
        waechterTest(jetzt = Instant.parse("2026-12-20T08:00:00Z")) {
            // Laufzeitenden 13.01., 13.02., 13.03.2027 …; mit 3 Monaten Frist ist erst der Stichtag 13.01.2027 (für 13.04.) noch offen.
            post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13", verlaengerungsperiodeMonate = 1))

            val uebersicht = get("/uebersicht").objekt()

            assertEquals(
                listOf(
                    "Fitnesspark · KUENDIGUNGSSTICHTAG · 2027-01-13 · 24 · dringend",
                    "Fitnesspark · LAUFZEITENDE_MIT_VERLAENGERUNG · 2027-01-13 · 24 · ruhig",
                ),
                uebersicht.liste("ereignisse"),
            )
        }

    @Test
    fun `am Laufzeitende selbst steht es mit 0 Tagen auf dem Zeitstrahl`() =
        waechterTest(jetzt = Instant.parse("2027-01-13T08:00:00Z")) {
            post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13"))

            assertEquals(
                listOf(
                    "Fitnesspark · LAUFZEITENDE_MIT_VERLAENGERUNG · 2027-01-13 · 0 · ruhig",
                    "Fitnesspark · KUENDIGUNGSSTICHTAG · 2027-10-13 · 273 · ruhig",
                ),
                get("/uebersicht").objekt().liste("ereignisse"),
            )
        }

    @Test
    fun `eine Subscription zeigt ihre nächste Zahlung mit Betrag, aber keine Frist`() =
        waechterTest(jetzt = Instant.parse("2026-11-29T08:00:00Z")) {
            post("/vertraege", subscription(vertragsbeginn = "2026-11-14", betrag = 15.90))

            val uebersicht = get("/uebersicht").objekt()

            assertEquals(listOf("Netflix · NAECHSTE_ZAHLUNG · 2026-12-14 · 15 · ruhig"), uebersicht.liste("ereignisse"))
            assertEquals("15.90", uebersicht.getValue("ereignisse").jsonArray[0].jsonObject.text("betrag"))
            assertEquals(emptyList(), uebersicht.liste("fristen"))
        }

    @Test
    fun `die nächste Zahlung fällt auf den Monatsletzten, wenn es den Tag nicht gibt, und driftet nicht ab`() {
        // Vertragsbeginn 31.01.2026, monatlich: 28.02., dann wieder 31.03. (ab dem Vertragsbeginn gerechnet, nicht 28.03.)
        val faelle = mapOf("2026-02-15" to "2026-02-28 · 13", "2026-03-01" to "2026-03-31 · 30", "2026-03-31" to "2026-03-31 · 0")
        for ((tag, erwartet) in faelle) {
            waechterTest(jetzt = Instant.parse("${tag}T08:00:00Z")) {
                post("/vertraege", subscription(vertragsbeginn = "2026-01-31"))
                assertEquals(listOf("Netflix · NAECHSTE_ZAHLUNG · $erwartet · ruhig"), get("/uebersicht").objekt().liste("ereignisse"), tag)
            }
        }
    }

    @Test
    fun `quartalsweise kommt die nächste Zahlung alle drei Monate`() =
        waechterTest(jetzt = Instant.parse("2026-11-29T08:00:00Z")) {
            post("/vertraege", subscription(vertragsbeginn = "2026-01-10", zahlungsintervall = "QUARTALSWEISE"))

            assertEquals(listOf("Netflix · NAECHSTE_ZAHLUNG · 2027-01-10 · 42 · ruhig"), get("/uebersicht").objekt().liste("ereignisse"))
        }

    @Test
    fun `jährlich ab einem 29_ Februar zahlt man in Nichtschaltjahren am 28_ Februar`() =
        waechterTest(jetzt = Instant.parse("2026-11-29T08:00:00Z")) {
            post("/vertraege", subscription(vertragsbeginn = "2024-02-29", zahlungsintervall = "JAEHRLICH"))

            assertEquals(listOf("Netflix · NAECHSTE_ZAHLUNG · 2027-02-28 · 91 · ruhig"), get("/uebersicht").objekt().liste("ereignisse"))
        }

    @Test
    fun `beginnt eine Subscription erst, ist die nächste Zahlung am Vertragsbeginn`() =
        waechterTest(jetzt = Instant.parse("2026-11-29T08:00:00Z")) {
            post("/vertraege", subscription(vertragsbeginn = "2027-01-05", zahlungsintervall = "HALBJAEHRLICH"))

            assertEquals(listOf("Netflix · NAECHSTE_ZAHLUNG · 2027-01-05 · 37 · ruhig"), get("/uebersicht").objekt().liste("ereignisse"))
        }

    @Test
    fun `eine gekündigte Subscription zeigt nur ihren Kündigungstermin, keine Zahlung`() =
        waechterTest(jetzt = Instant.parse("2026-11-29T08:00:00Z")) {
            val id = post("/vertraege", subscription(vertragsbeginn = "2026-11-14")).objekt().text("id")
            post("/vertraege/$id/kuendigung", buildJsonObject { put("kuendigungstermin", "2026-12-31") })

            assertEquals(listOf("Netflix · KUENDIGUNGSTERMIN · 2026-12-31 · 32 · ruhig"), get("/uebersicht").objekt().liste("ereignisse"))
        }

    @Test
    fun `der Zeitstrahl bekommt die nächsten Ereignisse jedes Laufzeitvertrags, auch nach mehr als 12 Monaten`() =
        waechterTest(jetzt = Instant.parse("2026-01-13T08:00:00Z")) {
            post("/vertraege", befristet(vertragsbeginn = "2026-01-13", laufzeitMonate = 30)) // Laufzeitende 13.07.2028
            // Wie ein Fitnessstudio-Vertrag mit 24 Monaten Laufzeit: Kündigungsstichtag 13.02.2027, Laufzeitende 13.01.2028.
            post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13", laufzeitMonate = 24, kuendigungsfrist = 11))

            val uebersicht = get("/uebersicht").objekt()

            assertEquals(
                listOf(
                    "Fitnesspark · KUENDIGUNGSSTICHTAG · 2027-02-13 · 396 · ruhig",
                    "Boulderhalle Jahreskarte · LAUFZEITENDE · 2028-07-13 · 912 · ruhig",
                ),
                uebersicht.liste("fristen"),
            )
            assertEquals(
                listOf(
                    "Fitnesspark · KUENDIGUNGSSTICHTAG · 2027-02-13 · 396 · ruhig",
                    "Fitnesspark · LAUFZEITENDE_MIT_VERLAENGERUNG · 2028-01-13 · 730 · ruhig",
                    "Boulderhalle Jahreskarte · LAUFZEITENDE · 2028-07-13 · 912 · ruhig",
                ),
                uebersicht.liste("ereignisse"),
            )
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
