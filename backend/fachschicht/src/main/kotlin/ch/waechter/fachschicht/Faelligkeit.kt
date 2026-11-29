package ch.waechter.fachschicht

import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** Wozu eine Benachrichtigung verschickt wird. */
enum class Anlass { KUENDIGUNGSERINNERUNG, ABLAUFBENACHRICHTIGUNG }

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
 * und sie noch nicht im Benachrichtigungsprotokoll steht. Jeder Benachrichtigungskanal zählt für sich: der des Vertrags,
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
        val (anlass, bezugsdatum, vorlaufzeiten) = vertrag.bezug(auswertung, einstellungen.vorlaufzeiten) ?: return@flatMap emptyList()
        val tage = heute.daysUntil(bezugsdatum)
        val imFenster = vorlaufzeiten.filter { tage in 0..it }
        benachrichtigungskanaele.mapNotNull { art ->
            val offen = imFenster.filterNot { protokolliert(Protokolleintrag(vertrag.id, anlass, bezugsdatum, it, art)) }
            if (offen.isEmpty()) null else FaelligeBenachrichtigung(vertrag, auswertung, anlass, bezugsdatum, tage, art, offen)
        }
    }
}

private data class Bezug(val anlass: Anlass, val bezugsdatum: LocalDate, val vorlaufzeiten: List<Int>)

/** Nur aktive Laufzeitverträge haben einen Bezug: Subscriptions und gekündigte oder beendete Verträge lösen nichts aus. */
private fun Vertrag.bezug(a: Auswertung, vorlaufzeiten: Vorlaufzeiten): Bezug? {
    if (a.status != Status.AKTIV) return null
    return when (laufzeitmodell) {
        is Laufzeitmodell.AutomatischeVerlaengerung -> a.kuendigungsstichtag?.let { Bezug(Anlass.KUENDIGUNGSERINNERUNG, it, vorlaufzeiten.kuendigungserinnerung) }
        is Laufzeitmodell.Befristet -> a.laufzeitende?.let { Bezug(Anlass.ABLAUFBENACHRICHTIGUNG, it, vorlaufzeiten.ablaufbenachrichtigung) }
        Laufzeitmodell.JederzeitKuendbar -> null
    }
}

/** Ob für diesen Benachrichtigungskanal ein Empfänger eingestellt ist. */
fun Empfaenger.hat(art: Benachrichtigungskanalart) = when (art) {
    Benachrichtigungskanalart.EMAIL -> email != null
    Benachrichtigungskanalart.PUSH -> ntfyTopic != null
}
