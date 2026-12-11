package ch.waechter.fachschicht

import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** Wozu eine Benachrichtigung verschickt wird. */
enum class Anlass { KUENDIGUNGSERINNERUNG, ABLAUFBENACHRICHTIGUNG, ZAHLUNGSERINNERUNG }

/** Die Zahlungserinnerung kommt immer genau so viele Tage vor der nächsten Zahlung; sie ist nicht einstellbar. */
const val ZAHLUNGSERINNERUNG_VORLAUFZEIT = 1

/** Ein Eintrag im Benachrichtigungsprotokoll: Was hier steht, geht nie ein zweites Mal hinaus. */
data class Protokolleintrag(
    val vertragId: String,
    val anlass: Anlass,
    val bezugsdatum: LocalDate,
    val vorlaufzeit: Int,
    val benachrichtigungskanal: Benachrichtigungskanalart,
)

/**
 * Eine fällige Benachrichtigung für einen Benachrichtigungskanal. Hat ein Ausfall mehrere Vorlaufzeiten verpasst,
 * geht trotzdem nur eine hinaus; protokolliert werden alle [vorlaufzeiten].
 */
data class FaelligeBenachrichtigung(
    val vertrag: Vertrag,
    val auswertung: Auswertung,
    val anlass: Anlass,
    val bezugsdatum: LocalDate,
    /** Tage von heute bis zum Bezugsdatum. */
    val tage: Int,
    val benachrichtigungskanal: Benachrichtigungskanalart,
    val vorlaufzeiten: List<Int>,
) {
    val protokolleintraege get() = vorlaufzeiten.map { Protokolleintrag(vertrag.id, anlass, bezugsdatum, it, benachrichtigungskanal) }
}

/**
 * Fällig ist eine Benachrichtigung, wenn der Vertrag aktiv ist, `Bezugsdatum − Vorlaufzeit ≤ heute ≤ Bezugsdatum` gilt
 * (bei Anlässen ohne Nachholen nur `heute = Bezugsdatum − Vorlaufzeit`) und sie noch nicht im Benachrichtigungsprotokoll steht. Jeder Benachrichtigungskanal zählt für sich: der des Vertrags,
 * sonst der Standard-Benachrichtigungskanal. Benachrichtigungskanäle ohne Empfänger fallen weg.
 */
fun faelligeBenachrichtigungen(
    vertraege: List<Vertrag>,
    heute: LocalDate,
    einstellungen: Einstellungen,
    protokolliert: (Protokolleintrag) -> Boolean,
): List<FaelligeBenachrichtigung> {
    val standard = einstellungen.benachrichtigung.standardBenachrichtigungskanaele
    val empfaenger = einstellungen.benachrichtigung.empfaenger
    return vertraege.flatMap { vertrag ->
        val benachrichtigungskanaele = (vertrag.benachrichtigungskanaele ?: standard).filter { empfaenger.hat(it) }
        val auswertung = vertrag.auswerten(heute)
        vertrag.bezuege(auswertung, einstellungen.vorlaufzeiten).flatMap { (anlass, bezugsdatum, vorlaufzeiten, nachholen) ->
            val tage = heute.daysUntil(bezugsdatum)
            val imFenster = vorlaufzeiten.filter { if (nachholen) tage in 0..it else tage == it }
            benachrichtigungskanaele.mapNotNull { art ->
                val offen = imFenster.filterNot { protokolliert(Protokolleintrag(vertrag.id, anlass, bezugsdatum, it, art)) }
                if (offen.isEmpty()) null else FaelligeBenachrichtigung(vertrag, auswertung, anlass, bezugsdatum, tage, art, offen)
            }
        }
    }
}

/** Worauf sich ein Anlass bezieht. Mit [nachholen] holt der nächste Lauf Verpasstes bis zum Bezugsdatum nach. */
private data class Bezug(val anlass: Anlass, val bezugsdatum: LocalDate, val vorlaufzeiten: List<Int>, val nachholen: Boolean)

/**
 * Nur aktive Verträge haben Bezüge; gekündigte und beendete lösen nichts aus. Eine Subscription erinnert an ihre nächste Zahlung,
 * ohne Nachholen: Wurde der Tag davor verpasst, fällt die Zahlungserinnerung weg.
 */
private fun Vertrag.bezuege(a: Auswertung, vorlaufzeiten: Vorlaufzeiten): List<Bezug> {
    if (a.status != Status.AKTIV) return emptyList()
    return when (laufzeitmodell) {
        is Laufzeitmodell.AutomatischeVerlaengerung -> listOfNotNull(a.kuendigungsstichtag?.let { Bezug(Anlass.KUENDIGUNGSERINNERUNG, it, vorlaufzeiten.kuendigungserinnerung, nachholen = true) })
        is Laufzeitmodell.Befristet -> listOfNotNull(a.laufzeitende?.let { Bezug(Anlass.ABLAUFBENACHRICHTIGUNG, it, vorlaufzeiten.ablaufbenachrichtigung, nachholen = true) })
        Laufzeitmodell.JederzeitKuendbar -> listOfNotNull(
            a.naechsteZahlung?.let { Bezug(Anlass.ZAHLUNGSERINNERUNG, it, listOf(ZAHLUNGSERINNERUNG_VORLAUFZEIT), nachholen = false) },
        )
    }
}

/** Ob für diesen Benachrichtigungskanal ein Empfänger eingestellt ist. */
fun Empfaenger.hat(art: Benachrichtigungskanalart) = when (art) {
    Benachrichtigungskanalart.EMAIL -> email != null
    Benachrichtigungskanalart.PUSH -> ntfyTopic != null
}
