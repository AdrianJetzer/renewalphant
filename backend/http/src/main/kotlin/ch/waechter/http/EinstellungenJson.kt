package ch.waechter.http

import ch.waechter.fachschicht.Absenderdaten
import ch.waechter.fachschicht.Benachrichtigungseinstellungen
import ch.waechter.fachschicht.Benachrichtigungskanalart
import ch.waechter.fachschicht.Einstellungen
import ch.waechter.fachschicht.Empfaenger
import ch.waechter.fachschicht.Umrechnungskurse
import ch.waechter.fachschicht.Vorlaufzeiten
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigDecimal
import java.time.ZoneId

/** Die Einstellungen, wie die API sie ausliefert und entgegennimmt. */
@Serializable
data class EinstellungenJson(
    val zeitzone: String? = null,
    val versandzeit: String? = null,
    val vorlaufzeiten: VorlaufzeitenJson = VorlaufzeitenJson(),
    val benachrichtigung: BenachrichtigungJson = BenachrichtigungJson(),
    val absenderdaten: AbsenderdatenJson = AbsenderdatenJson(),
    val umrechnungskurse: UmrechnungskurseJson = UmrechnungskurseJson(),
) {
    companion object {
        fun von(e: Einstellungen) = EinstellungenJson(
            zeitzone = e.zeitzone.id,
            versandzeit = e.versandzeit.toString(),
            vorlaufzeiten = VorlaufzeitenJson(e.vorlaufzeiten.kuendigungserinnerung, e.vorlaufzeiten.ablaufbenachrichtigung),
            benachrichtigung = BenachrichtigungJson(
                standardBenachrichtigungskanaele = e.benachrichtigung.standardBenachrichtigungskanaele.map { it.name },
                empfaenger = EmpfaengerJson(e.benachrichtigung.empfaenger.email, e.benachrichtigung.empfaenger.ntfyTopic),
            ),
            absenderdaten = AbsenderdatenJson(e.absenderdaten.name, e.absenderdaten.anschrift),
            umrechnungskurse = UmrechnungskurseJson(
                eurChf = JsonPrimitive(e.umrechnungskurse.eurChf),
                usdChf = JsonPrimitive(e.umrechnungskurse.usdChf),
                stand = e.umrechnungskurse.stand,
            ),
        )
    }
}

@Serializable
data class VorlaufzeitenJson(val kuendigungserinnerung: List<Int> = emptyList(), val ablaufbenachrichtigung: List<Int> = emptyList())

@Serializable
data class BenachrichtigungJson(val standardBenachrichtigungskanaele: List<String> = emptyList(), val empfaenger: EmpfaengerJson = EmpfaengerJson())

@Serializable
data class EmpfaengerJson(val email: String? = null, val ntfyTopic: String? = null)

@Serializable
data class AbsenderdatenJson(val name: String? = null, val anschrift: String? = null)

/** Kurse kommen roh an, damit ein falscher Typ eine Meldung am Feld ergibt; den Stand setzt der Server. */
@Serializable
data class UmrechnungskurseJson(val eurChf: JsonPrimitive? = null, val usdChf: JsonPrimitive? = null, val stand: LocalDate? = null)

private val HOECHSTER_KURS = BigDecimal(100)

private val VERSANDZEIT = Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")
internal val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
private val NTFY_TOPIC = Regex("^[A-Za-z0-9_-]{1,64}$")
private const val HOECHSTE_VORLAUFZEIT = 365

sealed interface Einstellungspruefung {
    data class Gueltig(val einstellungen: Einstellungen) : Einstellungspruefung
    data class Ungueltig(val fehler: Map<String, String>) : Einstellungspruefung
}

/** Prüft jede Angabe für sich und sammelt pro Feld eine Meldung. Leerraum gilt als nicht angegeben. */
fun EinstellungenJson.pruefen(): Einstellungspruefung {
    val fehler = linkedMapOf<String, String>()

    // Nur Namen aus der tz-Datenbank: Feste Abstände wie „+02:00“ nimmt nicht jeder Browser an.
    val zeitzone = zeitzone?.trim()?.takeIf { it in ZoneId.getAvailableZoneIds() }?.let { runCatching { TimeZone.of(it) }.getOrNull() }
    if (zeitzone == null) fehler["zeitzone"] = "Diese Zeitzone gibt es nicht."

    val versandzeit = versandzeit?.trim()?.takeIf(VERSANDZEIT::matches)?.let(LocalTime::parse)
    if (versandzeit == null) fehler["versandzeit"] = "Bitte die Versandzeit als HH:MM angeben, z. B. 08:00."

    fun vorlaufzeitenPruefen(feld: String, liste: List<Int>) {
        when {
            liste.isEmpty() -> fehler[feld] = "Bitte mindestens eine Vorlaufzeit angeben."
            liste.any { it !in 1..HOECHSTE_VORLAUFZEIT } -> fehler[feld] = "Jede Vorlaufzeit liegt zwischen 1 und $HOECHSTE_VORLAUFZEIT Tagen."
            liste.toSet().size != liste.size -> fehler[feld] = "Jede Vorlaufzeit nur einmal angeben."
        }
    }
    vorlaufzeitenPruefen("vorlaufzeiten.kuendigungserinnerung", vorlaufzeiten.kuendigungserinnerung)
    vorlaufzeitenPruefen("vorlaufzeiten.ablaufbenachrichtigung", vorlaufzeiten.ablaufbenachrichtigung)

    val gewaehlt = benachrichtigungskanalauswahl(benachrichtigung.standardBenachrichtigungskanaele, "Bitte mindestens einen Benachrichtigungskanal wählen.")
        .onFailure { fehler["benachrichtigung.standardBenachrichtigungskanaele"] = it.message!! }
        .getOrDefault(emptySet())

    /** Ein Empfänger muss gültig sein, wenn angegeben, und angegeben, wenn sein Benachrichtigungskanal gewählt ist. */
    fun empfaengerPruefen(feld: String, wert: String?, muster: Regex, ungueltig: String, fuer: Benachrichtigungskanalart, fehlt: String): String? {
        val text = wert.ohneLeerraum()
        when {
            text != null && !muster.matches(text) -> fehler["benachrichtigung.empfaenger.$feld"] = ungueltig
            text == null && fuer in gewaehlt -> fehler["benachrichtigung.empfaenger.$feld"] = fehlt
        }
        return text
    }
    val email = empfaengerPruefen(
        "email", benachrichtigung.empfaenger.email, EMAIL, "Das ist keine gültige E-Mail-Adresse.",
        Benachrichtigungskanalart.EMAIL, "Für Benachrichtigungen per E-Mail bitte eine E-Mail-Adresse angeben.",
    )
    val ntfyTopic = empfaengerPruefen(
        "ntfyTopic", benachrichtigung.empfaenger.ntfyTopic, NTFY_TOPIC, "Ein ntfy-Topic besteht aus Buchstaben, Ziffern, - und _, höchstens 64 Zeichen.",
        Benachrichtigungskanalart.PUSH, "Für Push-Benachrichtigungen bitte ein ntfy-Topic angeben.",
    )

    /** Ein Kurs ist eine Zahl über 0 und höchstens 100, mit höchstens vier Nachkommastellen. */
    fun kursPruefen(feld: String, wert: JsonPrimitive?): BigDecimal? {
        val kurs = wert?.takeUnless { it.isString }?.content?.toBigDecimalOrNull()
        val meldung = when {
            kurs == null -> "Bitte den Kurs als Zahl angeben, z. B. 0.93."
            kurs.signum() <= 0 || kurs > HOECHSTER_KURS -> "Der Kurs muss grösser als 0 und höchstens 100 sein."
            kurs.stripTrailingZeros().scale() > 4 -> "Der Kurs darf höchstens vier Nachkommastellen haben."
            else -> return kurs
        }
        fehler["umrechnungskurse.$feld"] = meldung
        return null
    }
    val eurChf = kursPruefen("eurChf", umrechnungskurse.eurChf)
    val usdChf = kursPruefen("usdChf", umrechnungskurse.usdChf)

    if (fehler.isNotEmpty() || zeitzone == null || versandzeit == null || eurChf == null || usdChf == null) return Einstellungspruefung.Ungueltig(fehler)
    return Einstellungspruefung.Gueltig(
        Einstellungen(
            zeitzone = zeitzone,
            versandzeit = versandzeit,
            vorlaufzeiten = Vorlaufzeiten(vorlaufzeiten.kuendigungserinnerung, vorlaufzeiten.ablaufbenachrichtigung),
            benachrichtigung = Benachrichtigungseinstellungen(gewaehlt, Empfaenger(email, ntfyTopic)),
            absenderdaten = Absenderdaten(absenderdaten.name.ohneLeerraum(), absenderdaten.anschrift.ohneLeerraum()),
            // Den Stand setzt der Server beim Speichern (mitStandDerKurse).
            umrechnungskurse = Umrechnungskurse(eurChf, usdChf),
        ),
    )
}

/** Prüft eine Auswahl an Benachrichtigungskanälen: mindestens einer, nur bekannte, jeder nur einmal. Die Meldung steckt im Fehler. */
fun benachrichtigungskanalauswahl(namen: List<String>, wennLeer: String): Result<Set<Benachrichtigungskanalart>> {
    val arten = namen.map { name -> Benachrichtigungskanalart.entries.firstOrNull { it.name == name } }
    val meldung = when {
        arten.isEmpty() -> wennLeer
        null in arten -> "Diesen Benachrichtigungskanal gibt es nicht."
        arten.toSet().size != arten.size -> "Jeden Benachrichtigungskanal nur einmal wählen."
        else -> return Result.success(arten.filterNotNull().toSet())
    }
    return Result.failure(IllegalArgumentException(meldung))
}

internal fun String?.ohneLeerraum() = this?.trim()?.takeIf { it.isNotEmpty() }

/** Über welchen Benachrichtigungskanal die Test-Benachrichtigung gehen soll. */
@Serializable
data class TestBenachrichtigungEingabe(val benachrichtigungskanal: Benachrichtigungskanalart = Benachrichtigungskanalart.EMAIL)
