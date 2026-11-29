package ch.waechter.http

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

private fun JsonObject.text(feld: String) = getValue(feld).jsonPrimitive.content

class WaehrungTest {
    @Test
    fun `ein Vertrag in EUR behält Betrag und Monatskosten in EUR`() = waechterTest {
        val erfasst = post("/vertraege", subscription(betrag = 60, zahlungsintervall = "QUARTALSWEISE", waehrung = "EUR"))

        assertEquals(HttpStatusCode.Created, erfasst.status, erfasst.text)
        val vertrag = erfasst.objekt()
        assertEquals("EUR", vertrag.text("waehrung"))
        assertEquals("60.00", vertrag.text("betrag"))
        assertEquals("20.00", vertrag.text("monatskosten"))
        assertEquals(vertrag, get("/vertraege/${vertrag.text("id")}").objekt())
    }

    @Test
    fun `ohne Währung gilt CHF`() = waechterTest {
        assertEquals("CHF", post("/vertraege", subscription()).objekt().text("waehrung"))
    }

    @Test
    fun `eine unbekannte Währung ergibt eine Meldung am Feld`() = waechterTest {
        val antwort = post("/vertraege", subscription(waehrung = "GBP"))

        assertEquals(HttpStatusCode.UnprocessableEntity, antwort.status)
        assertEquals("Diese Währung gibt es nicht.", antwort.objekt().getValue("fehler").jsonObject.text("waehrung"))
    }

    @Test
    fun `die Summen rechnen Fremdwährungen mit den Kursen in CHF um und sagen, welche umgerechnet sind`() =
        waechterTest(jetzt = Instant.parse("2026-11-29T08:00:00Z")) {
            kurseSetzen(eurChf = 0.9, usdChf = 0.8)
            post("/vertraege", subscription(name = "Netflix", betrag = 20, waehrung = "EUR")) // CHF 18.00
            post("/vertraege", subscription(name = "GitHub", betrag = 10, waehrung = "USD")) // CHF 8.00
            post("/vertraege", automatischeVerlaengerung(betrag = 89)) // CHF 89.00

            val kosten = get("/uebersicht").objekt().getValue("kosten").jsonObject

            assertEquals("115.00", kosten.text("monat"))
            assertEquals("1380.00", kosten.text("jahr"))
            assertEquals("26.00", kosten.text("subscriptions"))
            assertEquals("89.00", kosten.text("laufzeitvertraege"))
            val umgerechnet = kosten.getValue("umgerechnet").jsonObject
            assertEquals(listOf("true", "true", "false"), listOf("monat", "subscriptions", "laufzeitvertraege").map(umgerechnet::text))
            val netflix = get("/vertraege").json().jsonArray.map { it.jsonObject }.single { it.text("name") == "Netflix" }
            assertEquals(listOf("20.00", "18.00"), listOf(netflix.text("monatskosten"), netflix.text("monatskostenChf")))
        }

    @Test
    fun `Zahlungen und Fristen tragen die Währung des Vertrags`() =
        waechterTest(jetzt = Instant.parse("2026-09-27T08:00:00Z")) {
            post("/vertraege", subscription(vertragsbeginn = "2026-09-14", betrag = 15.90, waehrung = "USD"))
            post("/vertraege", automatischeVerlaengerung(waehrung = "EUR"))

            val uebersicht = get("/uebersicht").objekt()

            val zahlung = uebersicht.getValue("ereignisse").jsonArray.map { it.jsonObject }.single { it.text("art") == "NAECHSTE_ZAHLUNG" }
            assertEquals(listOf("NAECHSTE_ZAHLUNG", "15.90", "USD"), listOf(zahlung.text("art"), zahlung.text("betrag"), zahlung.text("waehrung")))
            val frist = uebersicht.getValue("fristen").jsonArray.single().jsonObject
            assertEquals("EUR", frist.text("waehrung"))
            assertEquals("1068.00", frist.getValue("verlaengerung").jsonObject.text("kosten"))
        }

    @Test
    fun `der Stand der Kurse ist der Tag ihrer letzten Änderung`() =
        waechterTest(jetzt = Instant.parse("2026-12-15T08:00:00Z")) {
            assertEquals("2026-11-29", kurse().text("stand"))

            kurseSetzen(eurChf = 0.93, usdChf = 0.8) // dieselben Kurse
            assertEquals("2026-11-29", kurse().text("stand"))

            kurseSetzen(eurChf = 0.95, usdChf = 0.8)
            assertEquals(listOf("0.95", "2026-12-15"), listOf(kurse().text("eurChf"), kurse().text("stand")))
        }

    @Test
    fun `ungültige Kurse ergeben eine Meldung am Feld`() = waechterTest {
        val einstellungen = mitEmpfaenger(get("/einstellungen").objekt())
        val kurse = buildJsonObject { put("eurChf", JsonPrimitive(0)); put("usdChf", JsonPrimitive(0.12345)) }

        val antwort = put("/einstellungen", JsonObject(einstellungen + ("umrechnungskurse" to kurse)))

        assertEquals(HttpStatusCode.UnprocessableEntity, antwort.status)
        val fehler = antwort.objekt().getValue("fehler").jsonObject
        assertEquals("Der Kurs muss grösser als 0 und höchstens 100 sein.", fehler.text("umrechnungskurse.eurChf"))
        assertEquals("Der Kurs darf höchstens vier Nachkommastellen haben.", fehler.text("umrechnungskurse.usdChf"))
    }
}

private suspend fun WaechterTest.kurse() = get("/einstellungen").objekt().getValue("umrechnungskurse").jsonObject

/** Setzt die Kurse; die übrigen Einstellungen bleiben, nur mit einer E-Mail-Adresse, damit sie sich speichern lassen. */
private suspend fun WaechterTest.kurseSetzen(eurChf: Number, usdChf: Number) {
    val einstellungen = mitEmpfaenger(get("/einstellungen").objekt())
    val kurse = buildJsonObject { put("eurChf", JsonPrimitive(eurChf)); put("usdChf", JsonPrimitive(usdChf)) }
    val antwort = put("/einstellungen", JsonObject(einstellungen + ("umrechnungskurse" to kurse)))
    check(antwort.status == HttpStatusCode.OK) { antwort.text }
}

private fun mitEmpfaenger(einstellungen: JsonObject): JsonObject {
    val benachrichtigung = einstellungen.getValue("benachrichtigung").jsonObject
    val empfaenger = JsonObject(benachrichtigung.getValue("empfaenger").jsonObject + ("email" to JsonPrimitive("anna@example.ch")))
    return JsonObject(einstellungen + ("benachrichtigung" to JsonObject(benachrichtigung + ("empfaenger" to empfaenger))))
}
