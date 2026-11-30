package ch.waechter.http

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

/** Der Anbieter wird über seine Webseite erfasst. */
class AnbieterTest {
    @Test
    fun `ohne Schema wird https ergänzt`() = waechterTest {
        val antwort = post("/vertraege", subscription(anbieter = "netflix.com"))
        assertEquals(HttpStatusCode.Created, antwort.status, antwort.text)
        assertEquals("https://netflix.com", antwort.objekt().text("anbieter"))
    }

    @Test
    fun `eine Webseite mit Schema und Pfad bleibt, wie sie eingegeben wurde`() = waechterTest {
        for (webseite in listOf("http://example.ch", "https://www.Netflix.com/ch-de/Account/")) {
            val antwort = post("/vertraege", subscription(anbieter = webseite))
            assertEquals(HttpStatusCode.Created, antwort.status, antwort.text)
            assertEquals(webseite, antwort.objekt().text("anbieter"))
        }
    }

    @Test
    fun `nur Webseiten gelten als Anbieter`() = waechterTest {
        for (eingabe in listOf("javascript:alert(1)", "mailto:abo@netflix.com", "ftp://netflix.com", "Netflix AG", "Netflix", "https://", "https://net flix.com")) {
            val antwort = post("/vertraege", subscription(anbieter = eingabe))
            assertEquals(HttpStatusCode.UnprocessableEntity, antwort.status, eingabe)
            assertEquals(
                "Bitte die Webseite des Anbieters angeben, z. B. netflix.com.",
                antwort.objekt().getValue("fehler").jsonObject.text("anbieter"),
                eingabe,
            )
        }
    }

    @Test
    fun `beim Bearbeiten gilt dieselbe Regel`() = waechterTest {
        val id = post("/vertraege", subscription(anbieter = "netflix.com")).objekt().text("id")
        assertEquals(HttpStatusCode.UnprocessableEntity, put("/vertraege/$id", subscription(anbieter = "Netflix AG")).status)
        assertEquals("https://spotify.com", put("/vertraege/$id", subscription(anbieter = "spotify.com")).objekt().text("anbieter"))
    }

    @Test
    fun `ein Vertrag von früher mit einem Namen als Anbieter bleibt lesbar, braucht beim Speichern aber eine Webseite`() = waechterTest {
        val id = post("/vertraege", subscription()).objekt().text("id")
        anbieterVonFrueher(id, "Netflix")

        assertEquals("Netflix", get("/vertraege/$id").objekt().text("anbieter"))
        assertEquals(HttpStatusCode.OK, get("/vertraege").status)
        assertEquals(HttpStatusCode.OK, get("/uebersicht").status)
        assertEquals(HttpStatusCode.UnprocessableEntity, put("/vertraege/$id", subscription(anbieter = "Netflix")).status)
    }
}
