package ch.waechter.fachschicht

import kotlinx.datetime.LocalDate
import java.math.BigDecimal

/** Ein Vertrag mit seinen erfassten Fakten (siehe GLOSSARY.md). Abgeleitete Werte werden nie gespeichert. */
data class Vertrag(
    val id: String,
    val name: String,
    val anbieter: String,
    val notiz: String?,
    val vertragsbeginn: LocalDate,
    /** Pro Zahlungsintervall, in [waehrung]. */
    val betrag: BigDecimal,
    val zahlungsintervall: Zahlungsintervall,
    val laufzeitmodell: Laufzeitmodell,
    val kuendigung: Kuendigung? = null,
    /** Überschreibt den Standard-Benachrichtigungskanal für diesen Vertrag; null heisst Standard aus den Einstellungen. */
    val benachrichtigungskanaele: Set<Benachrichtigungskanalart>? = null,
    /** Unter welcher Nummer der Anbieter den Vertrag führt. */
    val vertragsnummer: String? = null,
    val kuendigungsadresse: Kuendigungsadresse? = null,
    val waehrung: Waehrung = Waehrung.CHF,
)

/** Die Währung, in der ein Vertrag abgerechnet wird; sein Betrag steht immer in ihr. */
enum class Waehrung { CHF, EUR, USD }

/** Wohin die Kündigung beim Anbieter gehen muss: Postanschrift (mehrzeilig) und/oder E-Mail-Adresse, mindestens eins. */
data class Kuendigungsadresse(val post: String?, val email: String?) {
    init {
        require(post != null || email != null) { "Eine Kündigungsadresse braucht eine Postanschrift oder eine E-Mail-Adresse." }
    }

    companion object {
        /** Sind beide leer, ist keine Kündigungsadresse erfasst. */
        fun aus(post: String?, email: String?): Kuendigungsadresse? = if (post == null && email == null) null else Kuendigungsadresse(post, email)
    }
}

/** Die erfasste Tatsache, dass der Nutzer gekündigt hat. Ob rechtzeitig, prüft die App nicht. */
data class Kuendigung(val kuendigungstermin: LocalDate)

enum class Zahlungsintervall(val zahlungenProJahr: Int?) {
    MONATLICH(12),
    QUARTALSWEISE(4),
    HALBJAEHRLICH(2),
    JAEHRLICH(1),
    EINMALIG(null),
}

/** Die Regel, nach der ein Vertrag läuft und endet. */
sealed interface Laufzeitmodell {
    data object JederzeitKuendbar : Laufzeitmodell

    /** Endet ohne Kündigung am Laufzeitende. */
    data class Befristet(val laufzeitMonate: Int) : Laufzeitmodell

    /** Verlängert sich um die Verlängerungsperiode, wenn bis zum Kündigungsstichtag nicht gekündigt wird. */
    data class AutomatischeVerlaengerung(
        val laufzeitMonate: Int,
        val kuendigungsfrist: Kuendigungsfrist,
        val verlaengerungsperiodeMonate: Int,
    ) : Laufzeitmodell
}

data class Kuendigungsfrist(val menge: Int, val einheit: Einheit) {
    enum class Einheit { WOCHEN, MONATE }
}

enum class Gruppe { SUBSCRIPTION, LAUFZEITVERTRAG }

enum class Status { AKTIV, GEKUENDIGT, BEENDET }

val Laufzeitmodell.gruppe: Gruppe
    get() = when (this) {
        Laufzeitmodell.JederzeitKuendbar -> Gruppe.SUBSCRIPTION
        is Laufzeitmodell.Befristet, is Laufzeitmodell.AutomatischeVerlaengerung -> Gruppe.LAUFZEITVERTRAG
    }
