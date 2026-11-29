package ch.waechter.http

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

private fun JsonObject.text(feld: String) = getValue(feld).jsonPrimitive.content
private fun JsonObject.kuendigungstermin() = getValue("kuendigung").jsonObject.text("kuendigungstermin")
private val ohneAngabe = buildJsonObject {}
private fun termin(datum: String) = buildJsonObject { put("kuendigungstermin", datum) }

class KuendigungTest {
    @Test
    fun `bei automatischer Verlängerung ist der Kündigungstermin ohne Angabe das aktuelle Laufzeitende`() =
        waechterTest(jetzt = Instant.parse("2026-05-27T08:00:00Z")) {
            val id = post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13")).objekt().text("id")

            val antwort = post("/vertraege/$id/kuendigung", ohneAngabe)

            assertEquals(HttpStatusCode.OK, antwort.status, antwort.text)
            val vertrag = antwort.objekt()
            assertEquals("2027-01-13", vertrag.kuendigungstermin())
            assertEquals("GEKUENDIGT", vertrag.text("status"))
            assertEquals("2027-01-13", vertrag.text("laufzeitende"))
            assertEquals(JsonNull, vertrag["kuendigungsstichtag"])
            assertEquals("89.00", vertrag.text("monatskosten"))
            assertEquals(vertrag, get("/vertraege/$id").objekt())
        }

    @Test
    fun `ein gekündigter Vertrag verlängert sich nicht mehr und ist nach dem Kündigungstermin beendet`() =
        waechterTest(jetzt = Instant.parse("2026-10-01T08:00:00Z")) {
            val id = post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13")).objekt().text("id")
            post("/vertraege/$id/kuendigung", ohneAngabe)

            uhr.vorstellen(100.days) // 09.01.2027: Kündigungsstichtag längst vorbei, Kündigungstermin noch nicht erreicht
            anmelden() // die Session von vor 100 Tagen ist abgelaufen
            val gekuendigt = get("/vertraege/$id").objekt()
            assertEquals("GEKUENDIGT", gekuendigt.text("status"))
            assertEquals("2027-01-13", gekuendigt.text("laufzeitende"))

            uhr.vorstellen(5.days) // 14.01.2027
            val beendet = get("/vertraege/$id").objekt()
            assertEquals("BEENDET", beendet.text("status"))
            assertEquals("0.00", beendet.text("monatskosten"))
        }

    @Test
    fun `bei einer Subscription muss der Kündigungstermin angegeben werden`() = waechterTest {
        val id = post("/vertraege", subscription()).objekt().text("id")

        val ohne = post("/vertraege/$id/kuendigung", ohneAngabe)
        assertEquals(HttpStatusCode.UnprocessableEntity, ohne.status)
        assertEquals("Bitte einen Kündigungstermin angeben.", ohne.objekt().getValue("fehler").jsonObject.text("kuendigungstermin"))

        val mit = post("/vertraege/$id/kuendigung", termin("2026-12-31")).objekt()
        assertEquals("2026-12-31", mit.kuendigungstermin())
        assertEquals("GEKUENDIGT", mit.text("status"))
    }

    @Test
    fun `der Kündigungstermin darf nicht vor dem Vertragsbeginn liegen`() = waechterTest {
        val id = post("/vertraege", subscription()).objekt().text("id") // Vertragsbeginn 12.03.2021

        val antwort = post("/vertraege/$id/kuendigung", termin("2021-03-11"))

        assertEquals(HttpStatusCode.UnprocessableEntity, antwort.status)
        assertEquals(
            "Der Kündigungstermin darf nicht vor dem Vertragsbeginn liegen.",
            antwort.objekt().getValue("fehler").jsonObject.text("kuendigungstermin"),
        )
        assertEquals("AKTIV", get("/vertraege/$id").objekt().text("status"))
    }

    @Test
    fun `eine Kündigung lässt sich zurücknehmen, solange der Vertrag gekündigt ist`() =
        waechterTest(jetzt = Instant.parse("2026-05-27T08:00:00Z")) {
            val id = post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13")).objekt().text("id")
            assertEquals(HttpStatusCode.Conflict, delete("/vertraege/$id/kuendigung").status, "aktiv: nichts zurückzunehmen")
            post("/vertraege/$id/kuendigung", ohneAngabe)

            val zurueckgenommen = delete("/vertraege/$id/kuendigung")

            assertEquals(HttpStatusCode.OK, zurueckgenommen.status, zurueckgenommen.text)
            assertEquals("AKTIV", zurueckgenommen.objekt().text("status"))
            assertEquals(JsonNull, zurueckgenommen.objekt()["kuendigung"])
            assertEquals("2026-10-13", zurueckgenommen.objekt().text("kuendigungsstichtag"))
        }

    @Test
    fun `ein beendeter Vertrag lässt sich weder kündigen noch zurücknehmen`() =
        waechterTest(jetzt = Instant.parse("2026-12-30T08:00:00Z")) {
            val id = post("/vertraege", subscription()).objekt().text("id")
            post("/vertraege/$id/kuendigung", termin("2026-12-31"))
            uhr.vorstellen(2.days)

            assertEquals(HttpStatusCode.Conflict, delete("/vertraege/$id/kuendigung").status)
            assertEquals(HttpStatusCode.Conflict, post("/vertraege/$id/kuendigung", termin("2027-03-31")).status)
        }

    @Test
    fun `beendete Verträge fehlen in der Liste und erscheinen im Archiv`() =
        waechterTest(jetzt = Instant.parse("2026-12-30T08:00:00Z")) {
            val bleibt = post("/vertraege", subscription(name = "Spotify Premium", anbieter = "Spotify")).objekt().text("id")
            val gekuendigt = post("/vertraege", subscription(name = "Netflix")).objekt().text("id")
            post("/vertraege/$gekuendigt/kuendigung", termin("2026-12-31"))

            assertEquals(setOf(bleibt, gekuendigt), ids(get("/vertraege").json().jsonArray))

            uhr.vorstellen(2.days)

            assertEquals(setOf(bleibt), ids(get("/vertraege").json().jsonArray))
            assertEquals(setOf(gekuendigt), ids(get("/vertraege?status=BEENDET").json().jsonArray))
            assertEquals(setOf(bleibt, gekuendigt), ids(get("/vertraege?status=AKTIV&status=BEENDET").json().jsonArray))
        }

    @Test
    fun `ein unbekannter Status im Filter wird abgelehnt`() = waechterTest {
        assertEquals(HttpStatusCode.BadRequest, get("/vertraege?status=VERGESSEN").status)
    }

    @Test
    fun `beim Bearbeiten bleibt die Kündigung erhalten`() = waechterTest {
        val id = post("/vertraege", subscription()).objekt().text("id")
        post("/vertraege/$id/kuendigung", termin("2027-01-31"))

        val bearbeitet = put("/vertraege/$id", subscription(betrag = 22.90)).objekt()

        assertEquals("2027-01-31", bearbeitet.kuendigungstermin())
        assertEquals("GEKUENDIGT", bearbeitet.text("status"))
    }

    @Test
    fun `einen unbekannten Vertrag kann man nicht kündigen`() = waechterTest {
        assertEquals(HttpStatusCode.NotFound, post("/vertraege/gibt-es-nicht/kuendigung", termin("2027-01-31")).status)
        assertEquals(HttpStatusCode.NotFound, delete("/vertraege/gibt-es-nicht/kuendigung").status)
    }
}

private fun ids(vertraege: kotlinx.serialization.json.JsonArray) = vertraege.map { it.jsonObject.text("id") }.toSet()
