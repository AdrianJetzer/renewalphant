package ch.waechter.http

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private fun Antwort.meldung() = objekt().getValue("meldung").jsonPrimitive.content

class AnmeldungTest {
    @Test
    fun `ohne Session antworten alle Endpunkte ausser der Anmeldung mit 401`() = waechterTest(angemeldet = false) {
        for (pfad in listOf("/vertraege", "/vertraege/irgendeine", "/uebersicht")) {
            val antwort = get(pfad)
            assertEquals(HttpStatusCode.Unauthorized, antwort.status, pfad)
            assertEquals("Bitte zuerst anmelden.", antwort.meldung())
        }
        assertEquals(HttpStatusCode.Unauthorized, post("/vertraege", subscription()).status)
    }

    @Test
    fun `auch über Umwege im Pfad gibt es ohne Session nichts`() = waechterTest(angemeldet = false) {
        for (url in listOf("//api/vertraege", "/api//vertraege", "/api/vertraege/", "//api/uebersicht", "/api/session/../vertraege")) {
            val status = rohAbrufen(url)
            // 401, oder 404, wo der Umweg zu keiner Route führt: Hauptsache, keine Daten.
            assertTrue(status == HttpStatusCode.Unauthorized || status == HttpStatusCode.NotFound, "$url ergab $status")
        }
    }

    @Test
    fun `mit Passwort und Code angemeldet setzt die App ein Session-Cookie, das 30 Tage gilt`() = waechterTest(angemeldet = false) {
        val antwort = anmelden()

        assertEquals(HttpStatusCode.NoContent, antwort.status, antwort.text)
        val cookie = antwort.kopfzeilen.getAll("Set-Cookie")!!.single { it.startsWith("session=") }
        assertContains(cookie, "HttpOnly")
        assertContains(cookie, "Secure")
        assertContains(cookie, "SameSite=Strict")
        assertContains(cookie, "Max-Age=${30.days.inWholeSeconds}")
        assertContains(cookie, "Path=/")
        assertEquals(HttpStatusCode.OK, get("/vertraege").status)
    }

    @Test
    fun `mit falschem Passwort gibt es keine Session`() = waechterTest(angemeldet = false) {
        val antwort = anmelden(passwort = "falsch")

        assertEquals(HttpStatusCode.Unauthorized, antwort.status)
        assertEquals("Passwort oder Code ist falsch.", antwort.meldung())
        assertNull(session)
        assertEquals(HttpStatusCode.Unauthorized, get("/vertraege").status)
    }

    @Test
    fun `mit falschem Code gibt es keine Session`() = waechterTest(angemeldet = false) {
        val richtig = aktuellerCode()
        val falsch = ((richtig.toInt() + 1) % 1_000_000).toString().padStart(6, '0')

        val antwort = anmelden(code = falsch)

        assertEquals(HttpStatusCode.Unauthorized, antwort.status)
        assertEquals("Passwort oder Code ist falsch.", antwort.meldung())
        assertNull(session)
    }

    @Test
    fun `der Code des vorigen 30-Sekunden-Schritts gilt noch, der von davor nicht mehr`() = waechterTest(angemeldet = false) {
        val code = aktuellerCode()
        uhr.vorstellen(30.seconds)
        assertEquals(HttpStatusCode.NoContent, anmelden(code = code).status)

        session = null
        val alt = aktuellerCode()
        uhr.vorstellen(60.seconds)
        assertEquals(HttpStatusCode.Unauthorized, anmelden(code = alt).status)
    }

    @Test
    fun `ein Code lässt sich nur einmal verwenden`() = waechterTest(angemeldet = false) {
        val code = aktuellerCode()
        assertEquals(HttpStatusCode.NoContent, anmelden(code = code).status)
        session = null

        assertEquals(HttpStatusCode.Unauthorized, anmelden(code = code).status)
    }

    @Test
    fun `nach fünf Fehlversuchen sperrt die App die Anmeldung, auch für das richtige Passwort`() = waechterTest(angemeldet = false) {
        repeat(5) { assertEquals(HttpStatusCode.Unauthorized, anmelden(passwort = "falsch $it").status, "Versuch ${it + 1}") }

        val gesperrt = anmelden()
        assertEquals(HttpStatusCode.TooManyRequests, gesperrt.status)
        assertEquals("60", gesperrt.kopfzeilen["Retry-After"])
        assertEquals("Zu viele Fehlversuche. Bitte in 1 Minute erneut versuchen.", gesperrt.meldung())
        assertNull(session)

        uhr.vorstellen(1.minutes)
        assertEquals(HttpStatusCode.NoContent, anmelden().status)
    }

    @Test
    fun `die Sperre verdoppelt sich mit jedem weiteren Fehlversuch und zählt Passwort und Code gemeinsam`() = waechterTest(angemeldet = false) {
        repeat(3) { anmelden(passwort = "falsch") }
        repeat(2) { anmelden(code = "000000") } // fünfter Fehlversuch: 1 Minute
        uhr.vorstellen(1.minutes)

        anmelden(code = "000000") // sechster: 2 Minuten
        assertEquals("120", anmelden().kopfzeilen["Retry-After"])
        uhr.vorstellen(2.minutes)

        anmelden(passwort = "falsch") // siebter: 4 Minuten
        uhr.vorstellen(1.minutes)
        assertEquals("180", anmelden().kopfzeilen["Retry-After"])
    }

    @Test
    fun `eine erfolgreiche Anmeldung setzt die Fehlversuche zurück`() = waechterTest(angemeldet = false) {
        repeat(4) { anmelden(passwort = "falsch") }
        assertEquals(HttpStatusCode.NoContent, anmelden().status)
        session = null
        uhr.vorstellen(30.seconds) // neuer Code

        repeat(4) { assertEquals(HttpStatusCode.Unauthorized, anmelden(passwort = "falsch").status) }
    }

    @Test
    fun `nach dem Abmelden gilt die Session nicht mehr, auch nicht mit dem alten Cookie`() = waechterTest {
        val alteSession = assertNotNull(session)

        val antwort = delete("/session")

        assertEquals(HttpStatusCode.NoContent, antwort.status)
        assertNull(session, "Das Cookie wird gelöscht")
        session = alteSession
        assertEquals(HttpStatusCode.Unauthorized, get("/vertraege").status)
    }

    @Test
    fun `die Session läuft nach 30 Tagen ab`() = waechterTest {
        uhr.vorstellen(30.days - 1.seconds)
        assertEquals(HttpStatusCode.OK, get("/vertraege").status)

        uhr.vorstellen(1.seconds)
        assertEquals(HttpStatusCode.Unauthorized, get("/vertraege").status)
    }

    @Test
    fun `ein neu eingerichtetes TOTP-Geheimnis ersetzt das alte`() = waechterTest(angemeldet = false) {
        val alterCode = aktuellerCode()

        totpNeuEinrichten()

        assertEquals(HttpStatusCode.Unauthorized, anmelden(code = alterCode).status)
        assertEquals(HttpStatusCode.NoContent, anmelden().status)
    }

    @Test
    fun `ein neu eingerichtetes TOTP-Geheimnis beendet alle Sessions, etwa die auf einem gestohlenen Handy`() = waechterTest {
        assertEquals(HttpStatusCode.OK, get("/vertraege").status)

        totpNeuEinrichten()

        assertEquals(HttpStatusCode.Unauthorized, get("/vertraege").status)
    }

    @Test
    fun `ein unlesbarer Anmeldeversuch ergibt 400`() = waechterTest(angemeldet = false) {
        assertEquals(HttpStatusCode.BadRequest, post("/session", rohtext = "kein json").status)
    }
}
