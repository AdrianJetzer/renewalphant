package ch.waechter.http

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

private fun JsonObject.text(feld: String) = getValue(feld).jsonPrimitive.content

class LaufzeitvertragTest {
    @Test
    fun `ein Vertrag mit automatischer Verlängerung hat Laufzeitende, Kündigungsstichtag und Fortschritt`() =
        waechterTest(jetzt = Instant.parse("2026-05-27T08:00:00Z")) {
            val antwort = post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13"))

            assertEquals(HttpStatusCode.Created, antwort.status, antwort.text)
            val vertrag = antwort.objekt()
            assertEquals("LAUFZEITVERTRAG", vertrag.text("gruppe"))
            assertEquals("AKTIV", vertrag.text("status"))
            assertEquals("2027-01-13", vertrag.text("laufzeitende"))
            assertEquals("2026-10-13", vertrag.text("kuendigungsstichtag"))
            assertEquals("89.00", vertrag.text("monatskosten"))
            // 13.01.–13.10.2026 sind 273 Tage, bis 27.05. sind 134 vergangen.
            assertEquals(134.0 / 273, vertrag.getValue("fortschritt").jsonPrimitive.double, 0.0001)
            assertEquals(vertrag, get("/vertraege/${vertrag.text("id")}").objekt())
        }

    @Test
    fun `nach einem verpassten Kündigungsstichtag verlängert sich der Vertrag um die Verlängerungsperiode`() =
        waechterTest(jetzt = Instant.parse("2026-10-13T08:00:00Z")) {
            val id = post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13")).objekt().text("id")
            assertEquals("2026-10-13", get("/vertraege/$id").objekt().text("kuendigungsstichtag"))

            uhr.vorstellen(1.days)

            val verlaengert = get("/vertraege/$id").objekt()
            assertEquals("2028-01-13", verlaengert.text("laufzeitende"))
            assertEquals("2027-10-13", verlaengert.text("kuendigungsstichtag"))
        }

    @Test
    fun `heute ist der Tag in Zürich, nicht in UTC`() =
        // 13.10.2026, 23:30 UTC ist in Zürich bereits der 14.10.
        waechterTest(jetzt = Instant.parse("2026-10-13T23:30:00Z")) {
            val vertrag = post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13")).objekt()

            assertEquals("2027-10-13", vertrag.text("kuendigungsstichtag"))
        }

    @Test
    fun `ein befristeter Vertrag legt die einmalige Zahlung um und endet nach seinem Laufzeitende`() =
        waechterTest(jetzt = Instant.parse("2026-12-21T08:00:00Z")) {
            val vertrag = post("/vertraege", befristet(vertragsbeginn = "2025-12-21", betrag = 590)).objekt()

            assertEquals("LAUFZEITVERTRAG", vertrag.text("gruppe"))
            assertEquals("AKTIV", vertrag.text("status"))
            assertEquals("2026-12-21", vertrag.text("laufzeitende"))
            assertEquals(JsonNull, vertrag["kuendigungsstichtag"])
            assertEquals("49.17", vertrag.text("monatskosten"))

            uhr.vorstellen(1.days)

            val beendet = get("/vertraege/${vertrag.text("id")}").objekt()
            assertEquals("BEENDET", beendet.text("status"))
            assertEquals("0.00", beendet.text("monatskosten"))
        }

    @Test
    fun `eine Subscription hat weder Laufzeitende noch Kündigungsstichtag noch Fortschritt`() = waechterTest {
        val vertrag = post("/vertraege", subscription()).objekt()

        assertEquals(JsonNull, vertrag["laufzeitende"])
        assertEquals(JsonNull, vertrag["kuendigungsstichtag"])
        assertEquals(JsonNull, vertrag["fortschritt"])
    }

    @Test
    fun `aus einer Subscription wird beim Bearbeiten ein Laufzeitvertrag`() = waechterTest {
        val id = post("/vertraege", subscription()).objekt().text("id")

        val bearbeitet = put("/vertraege/$id", automatischeVerlaengerung(kuendigungsfrist = 6, einheit = "WOCHEN"))

        assertEquals(HttpStatusCode.OK, bearbeitet.status, bearbeitet.text)
        assertEquals("LAUFZEITVERTRAG", bearbeitet.objekt().text("gruppe"))
        assertEquals("2026-12-02", bearbeitet.objekt().text("kuendigungsstichtag"))
        assertEquals(bearbeitet.objekt(), get("/vertraege/$id").objekt())
        assertEquals(JsonPrimitive("WOCHEN"), get("/vertraege/$id").objekt().getValue("laufzeitmodell").let { it as JsonObject }
            .getValue("kuendigungsfrist").let { it as JsonObject }["einheit"])
    }
}
