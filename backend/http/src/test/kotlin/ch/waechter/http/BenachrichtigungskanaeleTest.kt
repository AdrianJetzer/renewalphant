package ch.waechter.http

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

private fun auswahl(vararg arten: String) = JsonArray(arten.map(::JsonPrimitive))

/** Empfänger für beide Benachrichtigungskanäle, dazu der gegebene Standard-Benachrichtigungskanal. */
private suspend fun WaechterTest.empfaengerFuerBeide(vararg standard: String) {
    val einstellungen = get("/einstellungen").objekt()
    val benachrichtigung = buildJsonObject {
        put("standardBenachrichtigungskanaele", auswahl(*standard))
        put("empfaenger", buildJsonObject { put("email", JsonPrimitive("anna@example.ch")); put("ntfyTopic", JsonPrimitive("waechter-anna")) })
    }
    val antwort = put("/einstellungen", JsonObject(einstellungen + ("benachrichtigung" to benachrichtigung)))
    check(antwort.status == HttpStatusCode.OK) { antwort.text }
}

/** Fitnesspark mit Kündigungsstichtag 13.10.2026, optional mit eigener Auswahl an Benachrichtigungskanälen. */
private suspend fun WaechterTest.fitnesspark(benachrichtigungskanaele: JsonElement = JsonNull): Antwort =
    post("/vertraege", JsonObject(automatischeVerlaengerung(vertragsbeginn = "2026-01-13") + ("benachrichtigungskanaele" to benachrichtigungskanaele)))

/** Wie viele Benachrichtigungen per E-Mail und per Push bisher hinausgingen. */
private fun WaechterTest.versendet() = email.empfangen.size to push.empfangen.size

private val DREISSIG_TAGE_VORHER = Instant.parse("2026-09-13T08:00:00Z")

class BenachrichtigungskanaeleTest {
    @Test
    fun `ohne eigene Auswahl gilt der Standard-Benachrichtigungskanal aus den Einstellungen`() = waechterTest(jetzt = DREISSIG_TAGE_VORHER) {
        empfaengerFuerBeide("PUSH")
        val vertrag = fitnesspark().objekt()
        assertEquals(JsonNull, vertrag["benachrichtigungskanaele"])

        benachrichtigungenVersenden()

        assertEquals(0 to 1, versendet())
        val versand = push.empfangen.single()
        assertEquals("waechter-anna", versand.empfaenger.ntfyTopic)
        assertEquals("Kündigungserinnerung: Fitnesspark – kündbar bis 13.10.2026", versand.benachrichtigung.betreff)
        assertEquals("https://waechter.test/vertraege/${vertrag.getValue("id").jsonPrimitive.content}", versand.benachrichtigung.link)
    }

    @Test
    fun `eine eigene Auswahl am Vertrag überschreibt den Standard-Benachrichtigungskanal`() = waechterTest(jetzt = DREISSIG_TAGE_VORHER) {
        empfaengerFuerBeide("EMAIL")
        val vertrag = fitnesspark(auswahl("PUSH")).objekt()
        assertEquals(auswahl("PUSH"), vertrag["benachrichtigungskanaele"])

        benachrichtigungenVersenden()

        assertEquals(0 to 1, versendet())
    }

    @Test
    fun `mit beiden Benachrichtigungskanälen geht die Benachrichtigung per E-Mail und per Push hinaus, je genau einmal`() =
        waechterTest(jetzt = DREISSIG_TAGE_VORHER) {
            empfaengerFuerBeide("EMAIL")
            fitnesspark(auswahl("EMAIL", "PUSH"))

            benachrichtigungenVersenden()
            benachrichtigungenVersenden()

            assertEquals(1 to 1, versendet())
        }

    @Test
    fun `scheitert nur Push, wird nur Push erneut versucht`() = waechterTest(jetzt = DREISSIG_TAGE_VORHER) {
        empfaengerFuerBeide("EMAIL", "PUSH")
        fitnesspark()

        push.fehlschlagen = true
        benachrichtigungenVersenden()
        assertEquals(1 to 0, versendet())

        push.fehlschlagen = false
        benachrichtigungenVersenden()
        assertEquals(1 to 1, versendet())
    }

    @Test
    fun `die eigene Auswahl lässt sich ändern und wieder auf den Standard zurücksetzen`() = waechterTest {
        val id = fitnesspark(auswahl("PUSH")).objekt().getValue("id").jsonPrimitive.content

        val beide = put("/vertraege/$id", JsonObject(automatischeVerlaengerung(vertragsbeginn = "2026-01-13") + ("benachrichtigungskanaele" to auswahl("EMAIL", "PUSH"))))
        assertEquals(auswahl("EMAIL", "PUSH"), beide.objekt()["benachrichtigungskanaele"])

        val standard = put("/vertraege/$id", automatischeVerlaengerung(vertragsbeginn = "2026-01-13")) // ohne Angabe
        assertEquals(JsonNull, standard.objekt()["benachrichtigungskanaele"])
        assertEquals(JsonNull, get("/vertraege/$id").objekt()["benachrichtigungskanaele"])
    }

    @Test
    fun `eine eigene Auswahl braucht mindestens einen bekannten Benachrichtigungskanal, jeden nur einmal`() = waechterTest {
        val faelle = mapOf(
            auswahl() to "Bitte mindestens einen Benachrichtigungskanal wählen oder den Standard verwenden.",
            auswahl("FAX") to "Diesen Benachrichtigungskanal gibt es nicht.",
            auswahl("PUSH", "PUSH") to "Jeden Benachrichtigungskanal nur einmal wählen.",
            JsonPrimitive("PUSH") to "Bitte eine Auswahl an Benachrichtigungskanälen angeben.",
        )
        for ((wert, meldung) in faelle) {
            val antwort = fitnesspark(wert)
            assertEquals(HttpStatusCode.UnprocessableEntity, antwort.status, "$wert")
            assertEquals(meldung, antwort.objekt().getValue("fehler").jsonObject.getValue("benachrichtigungskanaele").jsonPrimitive.content, "$wert")
        }
    }

    @Test
    fun `der Test-Push geht an das eingestellte ntfy-Topic`() = waechterTest {
        val testPush = buildJsonObject { put("benachrichtigungskanal", JsonPrimitive("PUSH")) }

        val ohneTopic = post("/einstellungen/test-benachrichtigung", testPush)
        assertEquals(HttpStatusCode.UnprocessableEntity, ohneTopic.status)
        assertEquals("Bitte zuerst ein ntfy-Topic in den Einstellungen speichern.", ohneTopic.objekt().getValue("meldung").jsonPrimitive.content)

        empfaengerFuerBeide("EMAIL")
        assertEquals(HttpStatusCode.NoContent, post("/einstellungen/test-benachrichtigung", testPush).status)
        assertEquals(0 to 1, versendet())
        assertEquals("Test-Push vom Vertrags-Wächter", push.empfangen.single().benachrichtigung.betreff)
    }
}
