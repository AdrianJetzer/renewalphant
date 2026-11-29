package ch.waechter.http

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

private val STANDARD = Json.parseToJsonElement(
    """
    {
      "zeitzone": "Europe/Zurich",
      "versandzeit": "08:00",
      "vorlaufzeiten": { "kuendigungserinnerung": [30, 7], "ablaufbenachrichtigung": [30] },
      "benachrichtigung": { "standardBenachrichtigungskanaele": ["EMAIL"], "empfaenger": { "email": null, "ntfyTopic": null } },
      "absenderdaten": { "name": null, "anschrift": null },
      "umrechnungskurse": { "eurChf": 0.93, "usdChf": 0.8, "stand": "2026-11-29" }
    }
    """,
).jsonObject

/** Gültige Einstellungen, die einzelne Tests gezielt abwandeln. */
private val GUELTIG = Json.parseToJsonElement(
    """
    {
      "zeitzone": "Europe/Berlin",
      "versandzeit": "07:30",
      "vorlaufzeiten": { "kuendigungserinnerung": [60, 14, 3], "ablaufbenachrichtigung": [21] },
      "benachrichtigung": { "standardBenachrichtigungskanaele": ["EMAIL", "PUSH"], "empfaenger": { "email": "anna@example.ch", "ntfyTopic": "waechter-anna_7" } },
      "absenderdaten": { "name": "Anna Muster", "anschrift": "Bahnhofstrasse 1\n8001 Zürich" },
      "umrechnungskurse": { "eurChf": 0.93, "usdChf": 0.8, "stand": "2026-11-29" }
    }
    """,
).jsonObject

/** Ersetzt den Wert unter einem Pfad wie „benachrichtigung.empfaenger.ntfyTopic“. */
private fun JsonObject.mit(pfad: String, wert: JsonElement): JsonObject {
    val teile = pfad.split('.', limit = 2)
    val neu = if (teile.size == 1) wert else getValue(teile[0]).jsonObject.mit(teile[1], wert)
    return JsonObject(this + (teile[0] to neu))
}

private fun zahlen(vararg z: Int) = JsonArray(z.map(::JsonPrimitive))
private fun texte(vararg t: String) = JsonArray(t.map(::JsonPrimitive))

class EinstellungenTest {
    @Test
    fun `solange nichts gespeichert ist, gelten die Standardwerte`() = waechterTest {
        val antwort = get("/einstellungen")

        assertEquals(HttpStatusCode.OK, antwort.status, antwort.text)
        assertEquals(STANDARD, antwort.objekt())
    }

    @Test
    fun `gespeicherte Einstellungen kommen so zurück, wie sie gespeichert wurden`() = waechterTest {
        val antwort = put("/einstellungen", GUELTIG)

        assertEquals(HttpStatusCode.OK, antwort.status, antwort.text)
        assertEquals(GUELTIG, antwort.objekt())
        assertEquals(GUELTIG, get("/einstellungen").objekt())
    }

    @Test
    fun `leere Absenderdaten und Leerraum werden als nicht angegeben gespeichert`() = waechterTest {
        val eingabe = GUELTIG
            .mit("absenderdaten", buildJsonObject { put("name", JsonPrimitive("  ")); put("anschrift", JsonNull) })
            .mit("benachrichtigung.empfaenger.email", JsonPrimitive("  anna@example.ch "))

        val gespeichert = put("/einstellungen", eingabe).objekt()

        assertEquals(JsonNull, gespeichert.getValue("absenderdaten").jsonObject["name"])
        assertEquals("anna@example.ch", gespeichert.getValue("benachrichtigung").jsonObject.getValue("empfaenger").jsonObject.getValue("email").jsonPrimitive.content)
    }

    @Test
    fun `ungültige Einstellungen werden mit einer Meldung pro Feld abgelehnt und nicht gespeichert`() = waechterTest {
        val faelle = listOf(
            Triple("zeitzone", JsonPrimitive("Mars/Olympus_Mons"), "Diese Zeitzone gibt es nicht."),
            // Nur Zeitzonen aus der tz-Datenbank, keine festen Abstände: Die kennt nicht jeder Browser.
            Triple("zeitzone", JsonPrimitive("+02:00"), "Diese Zeitzone gibt es nicht."),
            Triple("zeitzone", JsonPrimitive("UTC+2"), "Diese Zeitzone gibt es nicht."),
            Triple("versandzeit", JsonPrimitive("8:00"), "Bitte die Versandzeit als HH:MM angeben, z. B. 08:00."),
            Triple("versandzeit", JsonPrimitive("24:00"), "Bitte die Versandzeit als HH:MM angeben, z. B. 08:00."),
            Triple("vorlaufzeiten.kuendigungserinnerung", zahlen(30, 0), "Jede Vorlaufzeit liegt zwischen 1 und 365 Tagen."),
            Triple("vorlaufzeiten.ablaufbenachrichtigung", zahlen(366), "Jede Vorlaufzeit liegt zwischen 1 und 365 Tagen."),
            Triple("vorlaufzeiten.kuendigungserinnerung", zahlen(30, 7, 30), "Jede Vorlaufzeit nur einmal angeben."),
            Triple("vorlaufzeiten.ablaufbenachrichtigung", zahlen(), "Bitte mindestens eine Vorlaufzeit angeben."),
            Triple("benachrichtigung.standardBenachrichtigungskanaele", texte(), "Bitte mindestens einen Benachrichtigungskanal wählen."),
            Triple("benachrichtigung.standardBenachrichtigungskanaele", texte("EMAIL", "EMAIL"), "Jeden Benachrichtigungskanal nur einmal wählen."),
            Triple("benachrichtigung.standardBenachrichtigungskanaele", texte("FAX"), "Diesen Benachrichtigungskanal gibt es nicht."),
            Triple("benachrichtigung.empfaenger.email", JsonPrimitive("anna-at-example.ch"), "Das ist keine gültige E-Mail-Adresse."),
            Triple("benachrichtigung.empfaenger.email", JsonNull, "Für Benachrichtigungen per E-Mail bitte eine E-Mail-Adresse angeben."),
            Triple("benachrichtigung.empfaenger.ntfyTopic", JsonPrimitive(""), "Für Push-Benachrichtigungen bitte ein ntfy-Topic angeben."),
            Triple("benachrichtigung.empfaenger.ntfyTopic", JsonPrimitive("mit leerzeichen"), "Ein ntfy-Topic besteht aus Buchstaben, Ziffern, - und _, höchstens 64 Zeichen."),
        )
        for ((feld, wert, meldung) in faelle) {
            val antwort = put("/einstellungen", GUELTIG.mit(feld, wert))

            assertEquals(HttpStatusCode.UnprocessableEntity, antwort.status, "$feld = $wert: ${antwort.text}")
            assertEquals(mapOf(feld to meldung), antwort.objekt().getValue("fehler").jsonObject.mapValues { it.value.jsonPrimitive.content }, "$feld = $wert")
        }
        assertEquals(STANDARD, get("/einstellungen").objekt())
    }

    @Test
    fun `E-Mail-Adresse und ntfy-Topic braucht es nur für den gewählten Benachrichtigungskanal`() = waechterTest {
        val nurPush = GUELTIG
            .mit("benachrichtigung.standardBenachrichtigungskanaele", texte("PUSH"))
            .mit("benachrichtigung.empfaenger.email", JsonNull)

        assertEquals(HttpStatusCode.OK, put("/einstellungen", nurPush).status)
    }

    @Test
    fun `auch ältere Namen aus der tz-Datenbank sind gültige Zeitzonen`() = waechterTest {
        for (zone in listOf("Asia/Calcutta", "Africa/Asmera", "UTC", " Europe/Zurich ")) {
            assertEquals(HttpStatusCode.OK, put("/einstellungen", GUELTIG.mit("zeitzone", JsonPrimitive(zone))).status, zone)
        }
    }

    @Test
    fun `die Zeitzone bestimmt, welcher Tag heute ist`() =
        waechterTest(jetzt = Instant.parse("2026-11-29T23:30:00Z")) { // in Zürich schon der 30.11., 00:30
            post("/vertraege", befristet(vertragsbeginn = "2025-12-21")) // Laufzeitende 21.12.2026

            val zuerich = get("/uebersicht").objekt()
            assertEquals("2026-11-30", zuerich.getValue("heute").jsonPrimitive.content)
            assertEquals("21", zuerich.getValue("fristen").jsonArray[0].jsonObject.getValue("tage").jsonPrimitive.content)

            put("/einstellungen", GUELTIG.mit("zeitzone", JsonPrimitive("UTC")))

            val utc = get("/uebersicht").objekt()
            assertEquals("2026-11-29", utc.getValue("heute").jsonPrimitive.content)
            assertEquals("22", utc.getValue("fristen").jsonArray[0].jsonObject.getValue("tage").jsonPrimitive.content)
        }

    @Test
    fun `die längste Vorlaufzeit jeder Art bestimmt, ab wann eine Frist dringend ist`() =
        waechterTest(jetzt = Instant.parse("2026-09-27T08:00:00Z")) {
            post("/vertraege", automatischeVerlaengerung(vertragsbeginn = "2026-01-13")) // Kündigungsstichtag 13.10.2026: 16 Tage
            post("/vertraege", befristet(vertragsbeginn = "2025-12-21")) // Laufzeitende 21.12.2026: 85 Tage

            put(
                "/einstellungen",
                GUELTIG
                    .mit("vorlaufzeiten.kuendigungserinnerung", zahlen(7, 14))
                    .mit("vorlaufzeiten.ablaufbenachrichtigung", zahlen(90)),
            )

            val dringend = get("/uebersicht").objekt().getValue("fristen").jsonArray
                .map { it.jsonObject.getValue("dringend").jsonPrimitive.content }
            assertEquals(listOf("false", "true"), dringend)
        }
}
