package ch.waechter.fachschicht

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import java.math.BigDecimal
import java.math.RoundingMode

/** Die vom Nutzer änderbaren Vorgaben für alle Verträge. Geheimnisse gehören nicht dazu. Die Standardwerte gelten, solange nichts gespeichert ist. */
data class Einstellungen(
    val zeitzone: TimeZone = TimeZone.of("Europe/Zurich"),
    val versandzeit: LocalTime = LocalTime(8, 0),
    val vorlaufzeiten: Vorlaufzeiten = Vorlaufzeiten(),
    val benachrichtigung: Benachrichtigungseinstellungen = Benachrichtigungseinstellungen(),
    val absenderdaten: Absenderdaten = Absenderdaten(),
    val umrechnungskurse: Umrechnungskurse = Umrechnungskurse(),
)

/**
 * Wie viel CHF eine Einheit EUR bzw. USD wert ist, und seit wann. Der Nutzer führt die Kurse selbst nach; sie dienen nur
 * Summen über mehrere Verträge. Die Standardwerte entsprechen ungefähr dem Stand, an dem sie festgelegt wurden.
 */
data class Umrechnungskurse(
    val eurChf: BigDecimal = BigDecimal("0.93"),
    val usdChf: BigDecimal = BigDecimal("0.80"),
    val stand: LocalDate = LocalDate(2026, 11, 29),
) {
    /** Ein Betrag in [waehrung], umgerechnet in CHF und auf Rappen gerundet. */
    fun inChf(betrag: BigDecimal, waehrung: Waehrung): BigDecimal = when (waehrung) {
        Waehrung.CHF -> betrag
        Waehrung.EUR -> betrag.multiply(eurChf)
        Waehrung.USD -> betrag.multiply(usdChf)
    }.setScale(2, RoundingMode.HALF_UP)

    /** Dieselben Kurse? Der Stand zählt nicht. */
    fun gleicheKurse(andere: Umrechnungskurse) = eurChf.compareTo(andere.eurChf) == 0 && usdChf.compareTo(andere.usdChf) == 0
}

/** Der Stand der Kurse ist der Tag ihrer letzten Änderung: Bleiben sie gleich, bleibt er, sonst ist er [heute]. */
fun Einstellungen.mitStandDerKurse(bisher: Umrechnungskurse, heute: LocalDate): Einstellungen =
    copy(umrechnungskurse = umrechnungskurse.copy(stand = if (umrechnungskurse.gleicheKurse(bisher)) bisher.stand else heute))

/** Tage vor der Frist, je eine Benachrichtigung. Die längste bestimmt, ab wann eine Frist dringend ist. */
data class Vorlaufzeiten(
    val kuendigungserinnerung: List<Int> = listOf(30, 7),
    val ablaufbenachrichtigung: List<Int> = listOf(30),
)

/** Welcher Benachrichtigungskanal: E-Mail oder Push. Die angebundenen Kanäle selbst stehen im Modul benachrichtigung. */
enum class Benachrichtigungskanalart { EMAIL, PUSH }

data class Benachrichtigungseinstellungen(
    /** Der Standard-Benachrichtigungskanal: eine Auswahl, mindestens einer. */
    val standardBenachrichtigungskanaele: Set<Benachrichtigungskanalart> = setOf(Benachrichtigungskanalart.EMAIL),
    val empfaenger: Empfaenger = Empfaenger(),
)

/** Wohin Benachrichtigungen gehen: eine E-Mail-Adresse und ein ntfy-Topic für Push. */
data class Empfaenger(val email: String? = null, val ntfyTopic: String? = null)

/** Name und Anschrift des Nutzers für das Kündigungsschreiben. */
data class Absenderdaten(val name: String? = null, val anschrift: String? = null)
