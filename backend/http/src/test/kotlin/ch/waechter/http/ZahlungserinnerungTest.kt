package ch.waechter.http

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** Standardmässig per E-Mail an anna@example.ch; mit [ntfyTopic] ist auch Push möglich. */
private suspend fun WaechterTest.perEmail(ntfyTopic: String? = null) {
    val einstellungen = get("/einstellungen").objekt()
    val benachrichtigung = buildJsonObject {
        put("standardBenachrichtigungskanaele", JsonArray(listOf(JsonPrimitive("EMAIL"))))
        put("empfaenger", buildJsonObject { put("email", JsonPrimitive("anna@example.ch")); put("ntfyTopic", ntfyTopic?.let(::JsonPrimitive) ?: JsonNull) })
    }
    val antwort = put("/einstellungen", JsonObject(einstellungen + ("benachrichtigung" to benachrichtigung)))
    check(antwort.status == HttpStatusCode.OK) { antwort.text }
}

/** Die Betreffzeilen aller bisher per E-Mail verschickten Benachrichtigungen. */
private fun WaechterTest.betreffzeilen() = email.empfangen.map { it.benachrichtigung.betreff }

/** Netflix, CHF 18.90 monatlich ab 12.03.2021: Zahlungen jeweils am 12. */
private suspend fun WaechterTest.netflix() = post("/vertraege", subscription()).objekt().getValue("id").jsonPrimitive.content

private const val ERINNERUNG = "Morgen: Netflix, CHF 18.90"

class ZahlungserinnerungTest {
    @Test
    fun `die Zahlungserinnerung kommt am Tag vor der nächsten Zahlung`() =
        waechterTest(jetzt = Instant.parse("2026-12-10T08:00:00Z")) { // 2 Tage vor der Zahlung am 12.12.
            perEmail()
            val id = netflix()

            benachrichtigungenVersenden()
            assertEquals(emptyList(), betreffzeilen())

            uhr.vorstellen(1.days) // 11.12.: Tag davor
            benachrichtigungenVersenden()
            assertEquals(listOf(ERINNERUNG), betreffzeilen())
            val versand = email.empfangen.single()
            assertEquals("anna@example.ch", versand.empfaenger.email)
            assertEquals(
                """
                Morgen, am 12.12.2026, wird für Netflix CHF 18.90 fällig (monatlich). Netflix ist jederzeit kündbar.

                Zum Vertrag: https://waechter.test/vertraege/$id
                """.trimIndent(),
                versand.benachrichtigung.text,
            )
        }

    @Test
    fun `ein zweiter Lauf am selben Tag verschickt nichts doppelt`() =
        waechterTest(jetzt = Instant.parse("2026-12-11T08:00:00Z")) {
            perEmail()
            netflix()

            repeat(3) { benachrichtigungenVersenden() }

            assertEquals(listOf(ERINNERUNG), betreffzeilen())
        }

    @Test
    fun `am Zahlungstag kommt nichts, auch wenn der Tag davor verpasst wurde`() =
        waechterTest(jetzt = Instant.parse("2026-12-12T08:00:00Z")) {
            perEmail()
            netflix()

            benachrichtigungenVersenden()

            assertEquals(emptyList(), betreffzeilen())
        }

    @Test
    fun `nach der Zahlung kommt die nächste Zahlungserinnerung erst am Tag vor der folgenden Zahlung`() =
        waechterTest(jetzt = Instant.parse("2026-12-11T08:00:00Z")) {
            perEmail()
            netflix()
            benachrichtigungenVersenden()

            uhr.vorstellen(30.days) // 10.01.2027
            benachrichtigungenVersenden()
            assertEquals(1, email.empfangen.size)

            uhr.vorstellen(1.days) // 11.01.2027: Tag vor der Zahlung am 12.01.
            benachrichtigungenVersenden()
            assertEquals(listOf(ERINNERUNG, ERINNERUNG), betreffzeilen())
            assertTrue(email.empfangen.last().benachrichtigung.text.startsWith("Morgen, am 12.01.2027,"))
        }

    @Test
    fun `eine gekündigte Subscription bekommt keine Zahlungserinnerung`() =
        waechterTest(jetzt = Instant.parse("2026-12-11T08:00:00Z")) {
            perEmail()
            val id = netflix()
            post("/vertraege/$id/kuendigung", buildJsonObject { put("kuendigungstermin", JsonPrimitive("2026-12-31")) })

            benachrichtigungenVersenden()

            assertEquals(emptyList(), betreffzeilen())
        }

    @Test
    fun `Laufzeitverträge bekommen keine Zahlungserinnerung`() =
        waechterTest(jetzt = Instant.parse("2026-12-11T08:00:00Z")) { // Tag vor dem 12. eines Monats
            perEmail()
            post("/vertraege", befristet(vertragsbeginn = "2026-06-12", zahlungsintervall = "MONATLICH"))
            post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-06-12"))

            benachrichtigungenVersenden()

            assertEquals(emptyList(), betreffzeilen())
        }

    @Test
    fun `die Zahlungserinnerung kommt über den Benachrichtigungskanal des Vertrags`() =
        waechterTest(jetzt = Instant.parse("2026-12-11T08:00:00Z")) {
            perEmail(ntfyTopic = "waechter-anna")
            post("/vertraege", JsonObject(subscription() + ("benachrichtigungskanaele" to JsonArray(listOf(JsonPrimitive("PUSH"))))))
            post("/vertraege", JsonObject(subscription(name = "Spotify") + ("benachrichtigungskanaele" to JsonArray(listOf(JsonPrimitive("EMAIL"), JsonPrimitive("PUSH"))))))

            benachrichtigungenVersenden()

            assertEquals(listOf("Morgen: Spotify, CHF 18.90"), betreffzeilen())
            assertEquals(listOf(ERINNERUNG, "Morgen: Spotify, CHF 18.90"), push.empfangen.map { it.benachrichtigung.betreff })
        }

    @Test
    fun `mehrere Zahlungen am selben Tag bekommen je eine eigene Zahlungserinnerung`() =
        waechterTest(jetzt = Instant.parse("2026-12-11T08:00:00Z")) {
            perEmail()
            netflix()
            post("/vertraege", subscription(name = "Spotify", betrag = 12.95))

            benachrichtigungenVersenden()

            assertEquals(listOf(ERINNERUNG, "Morgen: Spotify, CHF 12.95"), betreffzeilen())
        }

    @Test
    fun `bei einem Vertragsbeginn in der Zukunft kommt die Zahlungserinnerung am Tag davor`() =
        waechterTest(jetzt = Instant.parse("2027-01-04T08:00:00Z")) {
            perEmail()
            post("/vertraege", subscription(vertragsbeginn = "2027-01-05"))

            benachrichtigungenVersenden()

            assertEquals(listOf(ERINNERUNG), betreffzeilen())
            assertTrue(email.empfangen.single().benachrichtigung.text.startsWith("Morgen, am 05.01.2027,"))
        }

    @Test
    fun `fällt die Zahlung auf den Monatsletzten, kommt die Zahlungserinnerung am Tag davor`() =
        waechterTest(jetzt = Instant.parse("2027-02-27T08:00:00Z")) { // Zahlungen am 31., im Februar also am 28.02.
            perEmail()
            post("/vertraege", subscription(vertragsbeginn = "2026-10-31"))

            benachrichtigungenVersenden()

            assertTrue(email.empfangen.single().benachrichtigung.text.startsWith("Morgen, am 28.02.2027,"))
        }

    @Test
    fun `der Betrag steht in der Währung des Vertrags`() =
        waechterTest(jetzt = Instant.parse("2026-12-11T08:00:00Z")) {
            perEmail()
            post("/vertraege", subscription(name = "Proton", betrag = 1299.5, zahlungsintervall = "JAEHRLICH", vertragsbeginn = "2025-12-12", waehrung = "EUR"))

            benachrichtigungenVersenden()

            assertEquals(listOf("Morgen: Proton, EUR 1'299.50"), betreffzeilen())
            assertTrue(email.empfangen.single().benachrichtigung.text.contains("wird für Proton EUR 1'299.50 fällig (jährlich)."))
        }
}
