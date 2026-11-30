package ch.waechter.http

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class SubscriptionTest {
    @Test
    fun `eine erfasste Subscription ist aktiv und lässt sich wieder lesen`() = waechterTest {
        val erfasst = post("/vertraege", subscription(notiz = "Familienkonto"))

        assertEquals(HttpStatusCode.Created, erfasst.status)
        val vertrag = erfasst.objekt()
        val id = vertrag.getValue("id").jsonPrimitive.content
        assertEquals("/api/vertraege/$id", erfasst.location)
        assertEquals(JsonPrimitive("Netflix"), vertrag["name"])
        assertEquals(JsonPrimitive("Familienkonto"), vertrag["notiz"])
        assertEquals(JsonPrimitive("2021-03-12"), vertrag["vertragsbeginn"])
        assertEquals(JsonPrimitive("SUBSCRIPTION"), vertrag["gruppe"])
        assertEquals(JsonPrimitive("AKTIV"), vertrag["status"])

        assertEquals(vertrag, get("/vertraege/$id").objekt())
    }

    @Test
    fun `die Monatskosten rechnen den Betrag auf einen Monat um, auf Rappen gerundet`() = waechterTest {
        val faelle = listOf(
            Triple(18.90, "MONATLICH", "18.90"),
            Triple(60, "QUARTALSWEISE", "20.00"),
            Triple(150, "HALBJAEHRLICH", "25.00"),
            Triple(83.99, "JAEHRLICH", "7.00"),
            Triple(100, "JAEHRLICH", "8.33"),
        )
        for ((betrag, zahlungsintervall, monatskosten) in faelle) {
            val vertrag = post("/vertraege", subscription(betrag = betrag, zahlungsintervall = zahlungsintervall)).objekt()

            assertEquals(monatskosten, vertrag.getValue("monatskosten").jsonPrimitive.content, "$betrag $zahlungsintervall")
        }
    }

    @Test
    fun `eine bearbeitete Subscription behält ihre ID und hat den neuen Betrag`() = waechterTest {
        val id = post("/vertraege", subscription(betrag = 18.90)).objekt().getValue("id").jsonPrimitive.content

        val bearbeitet = put("/vertraege/$id", subscription(betrag = 22.90, notiz = "Betrag ab März höher"))

        assertEquals(HttpStatusCode.OK, bearbeitet.status)
        assertEquals(JsonPrimitive(id), bearbeitet.objekt()["id"])
        assertEquals("22.90", bearbeitet.objekt().getValue("monatskosten").jsonPrimitive.content)
        assertEquals(bearbeitet.objekt(), get("/vertraege/$id").objekt())
    }

    @Test
    fun `erfasste Verträge erscheinen in der Liste der Verträge`() = waechterTest {
        val netflix = post("/vertraege", subscription(name = "Netflix")).objekt()
        val spotify = post("/vertraege", subscription(name = "Spotify Premium", anbieter = "https://www.spotify.com")).objekt()

        assertEquals(setOf(netflix, spotify), get("/vertraege").json().jsonArray.toSet())
    }

    @Test
    fun `einen unbekannten Vertrag gibt es nicht`() = waechterTest {
        assertEquals(HttpStatusCode.NotFound, get("/vertraege/gibt-es-nicht").status)
        assertEquals(HttpStatusCode.NotFound, put("/vertraege/gibt-es-nicht", subscription()).status)
    }
}
