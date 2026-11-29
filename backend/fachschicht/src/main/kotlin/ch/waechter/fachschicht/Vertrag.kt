package ch.waechter.fachschicht

import kotlinx.datetime.LocalDate
import java.math.BigDecimal
import java.math.RoundingMode

/** Ein Vertrag mit seinen erfassten Fakten (siehe GLOSSARY.md). Abgeleitete Werte werden nie gespeichert. */
data class Vertrag(
    val id: String,
    val name: String,
    val anbieter: String,
    val notiz: String?,
    val vertragsbeginn: LocalDate,
    /** In CHF, pro Zahlungsintervall. */
    val betrag: BigDecimal,
    val zahlungsintervall: Zahlungsintervall,
    val laufzeitmodell: Laufzeitmodell,
)

enum class Zahlungsintervall(val zahlungenProJahr: Int?) {
    MONATLICH(12),
    QUARTALSWEISE(4),
    HALBJAEHRLICH(2),
    JAEHRLICH(1),
    EINMALIG(null),
}

/** Die Regel, nach der ein Vertrag läuft und endet. Befristet und automatische Verlängerung folgen. */
sealed interface Laufzeitmodell {
    data object JederzeitKuendbar : Laufzeitmodell
}

enum class Gruppe { SUBSCRIPTION, LAUFZEITVERTRAG }

enum class Status { AKTIV, GEKUENDIGT, BEENDET }

val Vertrag.gruppe: Gruppe
    get() = when (laufzeitmodell) {
        Laufzeitmodell.JederzeitKuendbar -> Gruppe.SUBSCRIPTION
    }

/** Ohne Kündigung ist jeder Vertrag aktiv. */
val Vertrag.status: Status
    get() = Status.AKTIV

/** Der Betrag umgerechnet auf einen Monat, auf Rappen gerundet. */
val Vertrag.monatskosten: BigDecimal
    get() {
        val zahlungenProJahr = zahlungsintervall.zahlungenProJahr
            ?: error("Einmalige Zahlungen gibt es nur bei befristeten Verträgen.")
        return betrag.multiply(zahlungenProJahr.toBigDecimal()).divide(BigDecimal(12), 2, RoundingMode.HALF_UP)
    }

/** Höchster erlaubter Betrag. Schützt vor Tippfehlern und hält Beträge in Rappen speicherbar. */
val HOECHSTBETRAG = BigDecimal("1000000.00")

/** Fachliche Regel für den Betrag: Die deutsche Meldung, wenn sie verletzt ist, sonst null. */
fun betragVerstoss(betrag: BigDecimal): String? = when {
    betrag.signum() <= 0 -> "Der Betrag muss grösser als 0 sein."
    betrag > HOECHSTBETRAG -> "Der Betrag darf höchstens CHF 1'000'000.00 sein."
    betrag.stripTrailingZeros().scale() > 2 -> "Der Betrag darf höchstens zwei Nachkommastellen haben."
    else -> null
}

/** Fachliche Regel für das Zahlungsintervall: EINMALIG gibt es nur bei befristeten Verträgen. */
fun zahlungsintervallVerstoss(zahlungsintervall: Zahlungsintervall, laufzeitmodell: Laufzeitmodell): String? =
    when (laufzeitmodell) {
        Laufzeitmodell.JederzeitKuendbar ->
            if (zahlungsintervall == Zahlungsintervall.EINMALIG) "„Einmalig“ gibt es nur bei befristeten Verträgen." else null
    }
