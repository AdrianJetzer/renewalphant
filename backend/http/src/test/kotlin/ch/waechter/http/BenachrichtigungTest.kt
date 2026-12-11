package ch.waechter.http

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** Benachrichtigungen per E-Mail an anna@example.ch, mit den gegebenen Vorlaufzeiten für die Kündigungserinnerung. */
private suspend fun WaechterTest.perEmail(kuendigungserinnerung: List<Int> = listOf(30, 7)) {
    val einstellungen = get("/einstellungen").objekt()
    val benachrichtigung = buildJsonObject {
        put("standardBenachrichtigungskanaele", JsonArray(listOf(JsonPrimitive("EMAIL"))))
        put("empfaenger", buildJsonObject { put("email", JsonPrimitive("anna@example.ch")); put("ntfyTopic", JsonNull) })
    }
    val vorlaufzeiten = buildJsonObject {
        put("kuendigungserinnerung", JsonArray(kuendigungserinnerung.map(::JsonPrimitive)))
        put("ablaufbenachrichtigung", einstellungen.getValue("vorlaufzeiten").jsonObject.getValue("ablaufbenachrichtigung"))
    }
    val antwort = put("/einstellungen", kotlinx.serialization.json.JsonObject(einstellungen + mapOf("benachrichtigung" to benachrichtigung, "vorlaufzeiten" to vorlaufzeiten)))
    check(antwort.status == HttpStatusCode.OK) { antwort.text }
}

/** Die Betreffzeilen aller bisher per E-Mail verschickten Benachrichtigungen. */
private fun WaechterTest.betreffzeilen() = email.empfangen.map { it.benachrichtigung.betreff }

/** Fitnesspark: Kündigungsstichtag 13.10.2026, Laufzeitende 13.01.2027. */
private suspend fun WaechterTest.fitnesspark() = post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13")).objekt().getValue("id").jsonPrimitive.content

private const val ERINNERUNG = "Kündigungserinnerung: Fitnesspark – kündbar bis 13.10.2026"

class BenachrichtigungTest {
    @Test
    fun `die Kündigungserinnerung kommt 30 und 7 Tage vor dem Kündigungsstichtag`() =
        waechterTest(jetzt = Instant.parse("2026-09-12T08:00:00Z")) { // 31 Tage vorher
            perEmail()
            val id = fitnesspark()

            benachrichtigungenVersenden()
            assertEquals(emptyList(), betreffzeilen())

            uhr.vorstellen(1.days) // 30 Tage vorher
            benachrichtigungenVersenden()
            assertEquals(listOf(ERINNERUNG), betreffzeilen())
            val erste = email.empfangen.single()
            assertEquals("anna@example.ch", erste.empfaenger.email)
            assertContains(erste.benachrichtigung.text, "Fitnesspark lässt sich noch bis Dienstag, 13.10.2026 kündigen, also in 30 Tagen.")
            assertContains(erste.benachrichtigung.text, "Ohne Kündigung verlängert sich der Vertrag bis 13.01.2028 und kostet dann CHF 1'068.00 mehr.")
            assertContains(erste.benachrichtigung.text, "Bis dahin muss die Kündigung beim Anbieter (https://www.fitnesspark.ch) eingegangen sein.")
            assertContains(erste.benachrichtigung.text, "https://waechter.test/vertraege/$id")

            uhr.vorstellen(22.days) // 8 Tage vorher
            benachrichtigungenVersenden()
            assertEquals(1, email.empfangen.size)

            uhr.vorstellen(1.days) // 7 Tage vorher
            benachrichtigungenVersenden()
            assertEquals(listOf(ERINNERUNG, ERINNERUNG), betreffzeilen())
            assertContains(email.empfangen.last().benachrichtigung.text, "also in 7 Tagen.")

            uhr.vorstellen(7.days) // am Kündigungsstichtag selbst
            benachrichtigungenVersenden()
            assertEquals(2, email.empfangen.size)
        }

    @Test
    fun `die Kosten der Verlängerung stehen in der Währung des Vertrags`() =
        waechterTest(jetzt = Instant.parse("2026-09-13T08:00:00Z")) { // 30 Tage vor dem Kündigungsstichtag
            perEmail()
            post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13", betrag = 1250, waehrung = "EUR"))

            benachrichtigungenVersenden()

            assertContains(email.empfangen.single().benachrichtigung.text, "und kostet dann EUR 15'000.00 mehr.")
        }

    @Test
    fun `jede Benachrichtigung geht genau einmal hinaus, auch wenn der Lauf mehrmals am Tag läuft`() =
        waechterTest(jetzt = Instant.parse("2026-09-13T08:00:00Z")) {
            perEmail()
            fitnesspark()

            repeat(3) { benachrichtigungenVersenden() }

            assertEquals(listOf(ERINNERUNG), betreffzeilen())
        }

    @Test
    fun `was ein Ausfall verpasst hat, holt der nächste Lauf nach, aber nur mit einer E-Mail`() =
        waechterTest(jetzt = Instant.parse("2026-10-10T08:00:00Z")) { // 3 Tage vorher: 30 und 7 Tage sind beide verpasst
            perEmail()
            fitnesspark()

            benachrichtigungenVersenden()
            assertEquals(listOf(ERINNERUNG), betreffzeilen())
            assertContains(email.empfangen.single().benachrichtigung.text, "also in 3 Tagen.")

            uhr.vorstellen(1.days)
            benachrichtigungenVersenden()
            assertEquals(1, email.empfangen.size)
        }

    @Test
    fun `nach einer Verlängerung gibt es neue Benachrichtigungen für den neuen Kündigungsstichtag`() =
        waechterTest(jetzt = Instant.parse("2026-09-13T08:00:00Z")) {
            perEmail()
            fitnesspark()
            benachrichtigungenVersenden()

            uhr.vorstellen(365.days) // 13.09.2027: verlängert, nächster Kündigungsstichtag 13.10.2027
            benachrichtigungenVersenden()

            assertEquals(listOf(ERINNERUNG, "Kündigungserinnerung: Fitnesspark – kündbar bis 13.10.2027"), betreffzeilen())
        }

    @Test
    fun `eine längere Vorlaufzeit wirkt sofort, ohne auf die nächste Frist zu warten`() =
        waechterTest(jetzt = Instant.parse("2026-08-30T08:00:00Z")) { // 44 Tage vorher
            perEmail()
            fitnesspark()
            benachrichtigungenVersenden()
            assertEquals(emptyList(), betreffzeilen())

            perEmail(kuendigungserinnerung = listOf(45, 7))
            benachrichtigungenVersenden()

            assertEquals(listOf(ERINNERUNG), betreffzeilen())
            assertContains(email.empfangen.single().benachrichtigung.text, "also in 44 Tagen.")
        }

    @Test
    fun `gekündigte Verträge lösen nichts aus, Subscriptions ausserhalb des Tags vor der Zahlung auch nicht`() =
        waechterTest(jetzt = Instant.parse("2026-09-13T08:00:00Z")) { // Netflix zahlt am 12., die Zahlungserinnerung kam also gestern
            perEmail()
            val id = fitnesspark()
            post("/vertraege/$id/kuendigung", rohtext = "")
            post("/vertraege", subscription())

            benachrichtigungenVersenden()

            assertEquals(emptyList(), betreffzeilen())
        }

    @Test
    fun `die Ablaufbenachrichtigung kommt vor dem Laufzeitende eines befristeten Vertrags`() =
        waechterTest(jetzt = Instant.parse("2026-11-21T08:00:00Z")) { // 30 Tage vor dem 21.12.2026
            perEmail()
            post("/vertraege", befristet(vertragsbeginn = "2025-12-21"))

            benachrichtigungenVersenden()

            assertEquals(listOf("Ablaufbenachrichtigung: Boulderhalle Jahreskarte – läuft aus am 21.12.2026"), betreffzeilen())
            assertContains(email.empfangen.single().benachrichtigung.text, "Boulderhalle Jahreskarte läuft am Montag, 21.12.2026 aus, also in 30 Tagen.")
        }

    @Test
    fun `scheitert der Versand, wird nichts protokolliert und der nächste Lauf versucht es erneut`() =
        waechterTest(jetzt = Instant.parse("2026-09-13T08:00:00Z")) {
            perEmail()
            fitnesspark()

            email.fehlschlagen = true
            benachrichtigungenVersenden()
            assertEquals(emptyList(), betreffzeilen())

            email.fehlschlagen = false
            benachrichtigungenVersenden()
            benachrichtigungenVersenden()
            assertEquals(listOf(ERINNERUNG), betreffzeilen())
        }

    @Test
    fun `ohne gewählten Benachrichtigungskanal E-Mail geht keine E-Mail hinaus`() =
        waechterTest(jetzt = Instant.parse("2026-09-13T08:00:00Z")) {
            fitnesspark() // Standard: E-Mail, aber keine Adresse eingestellt

            benachrichtigungenVersenden()

            assertEquals(emptyList(), betreffzeilen())
        }

    @Test
    fun `die Test-E-Mail geht an die eingestellte Adresse`() = waechterTest {
        val ohneAdresse = post("/einstellungen/test-benachrichtigung", rohtext = "")
        assertEquals(HttpStatusCode.UnprocessableEntity, ohneAdresse.status)
        assertEquals("Bitte zuerst eine E-Mail-Adresse in den Einstellungen speichern.", ohneAdresse.objekt().getValue("meldung").jsonPrimitive.content)

        perEmail()
        assertEquals(HttpStatusCode.NoContent, post("/einstellungen/test-benachrichtigung", rohtext = "").status)
        assertEquals(listOf("Test-E-Mail von Renewalphant"), betreffzeilen())
        assertEquals("anna@example.ch", email.empfangen.single().empfaenger.email)

        email.fehlschlagen = true
        val gescheitert = post("/einstellungen/test-benachrichtigung", rohtext = "")
        assertEquals(HttpStatusCode.BadGateway, gescheitert.status)
        assertEquals("Die E-Mail liess sich nicht verschicken: Testfehler", gescheitert.objekt().getValue("meldung").jsonPrimitive.content)
    }
}
