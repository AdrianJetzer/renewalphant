package ch.waechter.fachschicht

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import java.math.BigDecimal

/**
 * Was die Startseite braucht: anstehende Fristen, Ereignisse der nächsten 12 Monate und Kosten.
 * Eine Frist ist ein Ereignis, das ein Kündigungsstichtag oder ein Laufzeitende ist (siehe [Ereignis.Art.istFrist]).
 */
data class Uebersicht(val heute: LocalDate, val fristen: List<Ereignis>, val ereignisse: List<Ereignis>, val kosten: Kosten)

/** Ein Tag auf dem Zeitstrahl. Ist es ein Kündigungsstichtag oder das Laufzeitende eines befristeten Vertrags, ist es zugleich eine Frist. */
data class Ereignis(
    val vertrag: Vertrag,
    val art: Art,
    val datum: LocalDate,
    val tage: Int,
    val dringend: Boolean,
    /** Was passiert, wenn der Kündigungsstichtag verstreicht. Nur bei Kündigungsstichtagen. */
    val verlaengerung: Verlaengerung?,
    /** Der Betrag, der an diesem Tag fällig wird. Nur bei der nächsten Zahlung. */
    val betrag: BigDecimal? = null,
) {
    enum class Art(val istFrist: Boolean) {
        KUENDIGUNGSSTICHTAG(true),

        /** Laufzeitende eines befristeten Vertrags. */
        LAUFZEITENDE(true),

        /** Laufzeitende eines Vertrags mit automatischer Verlängerung: Ohne Kündigung verlängert er sich an diesem Tag. */
        LAUFZEITENDE_MIT_VERLAENGERUNG(false),

        /** Der nächste Tag, an dem der Betrag einer Subscription fällig wird. */
        NAECHSTE_ZAHLUNG(false),
        KUENDIGUNGSTERMIN(false),
    }
}

/** Das Laufzeitende nach einer Verlängerung und was sie kostet (Monatskosten × Verlängerungsperiode). */
data class Verlaengerung(val bis: LocalDate, val kosten: BigDecimal)

/** Kosten aller nicht beendeten Verträge, in CHF umgerechnet. */
data class Kosten(
    val monat: BigDecimal,
    val jahr: BigDecimal,
    val subscriptions: BigDecimal,
    val laufzeitvertraege: BigDecimal,
    val anzahlAktiv: Int,
    /** Welche Summen eine Fremdwährung enthalten und darum nur ungefähr stimmen; [Umgerechnet.monat] gilt auch für [jahr]. */
    val umgerechnet: Umgerechnet,
) {
    data class Umgerechnet(val monat: Boolean, val subscriptions: Boolean, val laufzeitvertraege: Boolean)
}

/** Dringend ist eine Frist innerhalb der längsten Vorlaufzeit ihrer Art. */
fun uebersicht(
    vertraege: List<Vertrag>,
    heute: LocalDate,
    vorlaufzeiten: Vorlaufzeiten = Vorlaufzeiten(),
    umrechnungskurse: Umrechnungskurse = Umrechnungskurse(),
): Uebersicht {
    val ausgewertet = vertraege.map { it to it.auswerten(heute) }.filter { (_, a) -> a.status != Status.BEENDET }
    val alle = ausgewertet.flatMap { (v, a) -> v.ereignisse(a, heute, vorlaufzeiten) }
        .sortedWith(compareBy({ it.datum }, { it.vertrag.name }))
    val horizont = heute.plus(12, DateTimeUnit.MONTH)
    return Uebersicht(
        heute = heute,
        fristen = alle.filter { it.art.istFrist },
        ereignisse = alle.filter { it.datum <= horizont },
        kosten = kosten(ausgewertet, umrechnungskurse),
    )
}

/**
 * Die nächsten Ereignisse eines nicht beendeten Vertrags: gekündigt nur der Kündigungstermin, bei automatischer Verlängerung
 * der Kündigungsstichtag und das Laufzeitende, bei befristeten Verträgen das Laufzeitende, bei Subscriptions die nächste Zahlung.
 */
private fun Vertrag.ereignisse(a: Auswertung, heute: LocalDate, vorlaufzeiten: Vorlaufzeiten): List<Ereignis> {
    fun ereignis(art: Ereignis.Art, datum: LocalDate, verlaengerung: Verlaengerung? = null, betrag: BigDecimal? = null): Ereignis {
        val tage = heute.daysUntil(datum)
        return Ereignis(this, art, datum, tage, dringend = vorlaufzeiten.dringendBis(art)?.let { tage <= it } == true, verlaengerung, betrag)
    }
    val modell = laufzeitmodell
    return when {
        kuendigung != null -> listOf(ereignis(Ereignis.Art.KUENDIGUNGSTERMIN, kuendigung.kuendigungstermin))
        a.kuendigungsstichtag != null -> listOfNotNull(
            ereignis(Ereignis.Art.KUENDIGUNGSSTICHTAG, a.kuendigungsstichtag, verlaengerung(a)),
            a.naechstesLaufzeitende?.let { ereignis(Ereignis.Art.LAUFZEITENDE_MIT_VERLAENGERUNG, it) },
        )
        modell is Laufzeitmodell.Befristet && a.laufzeitende != null -> listOf(ereignis(Ereignis.Art.LAUFZEITENDE, a.laufzeitende))
        a.naechsteZahlung != null -> listOf(ereignis(Ereignis.Art.NAECHSTE_ZAHLUNG, a.naechsteZahlung, betrag = betrag))
        else -> emptyList()
    }
}

/** Was passiert, wenn der Kündigungsstichtag verstreicht: Nur bei automatischer Verlängerung ohne Kündigung. */
fun Vertrag.verlaengerung(a: Auswertung): Verlaengerung? {
    val modell = laufzeitmodell as? Laufzeitmodell.AutomatischeVerlaengerung ?: return null
    val bis = a.laufzeitendeNachVerlaengerung ?: return null
    return Verlaengerung(bis, kosten = a.monatskosten.multiply(modell.verlaengerungsperiodeMonate.toBigDecimal()))
}

/** Die Monatskosten jedes Vertrags in CHF umgerechnet, dann summiert. */
private fun kosten(nichtBeendet: List<Pair<Vertrag, Auswertung>>, kurse: Umrechnungskurse): Kosten {
    fun summe(auswahl: List<Pair<Vertrag, Auswertung>>) =
        auswahl.fold(BigDecimal("0.00")) { s, (v, a) -> s + kurse.inChf(a.monatskosten, v.waehrung) }
    fun umgerechnet(auswahl: List<Pair<Vertrag, Auswertung>>) = auswahl.any { (v, _) -> v.waehrung != Waehrung.CHF }
    val subscriptions = nichtBeendet.filter { (_, a) -> a.gruppe == Gruppe.SUBSCRIPTION }
    val laufzeitvertraege = nichtBeendet.filter { (_, a) -> a.gruppe == Gruppe.LAUFZEITVERTRAG }
    val monat = summe(nichtBeendet)
    return Kosten(
        monat = monat,
        jahr = monat.multiply(BigDecimal(12)),
        subscriptions = summe(subscriptions),
        laufzeitvertraege = summe(laufzeitvertraege),
        anzahlAktiv = nichtBeendet.count { (_, a) -> a.status == Status.AKTIV },
        umgerechnet = Kosten.Umgerechnet(umgerechnet(nichtBeendet), umgerechnet(subscriptions), umgerechnet(laufzeitvertraege)),
    )
}

/** Bis wie viele Tage vor einer Frist dieser Art sie dringend ist; null, wenn das Ereignis keine Frist ist. */
private fun Vorlaufzeiten.dringendBis(art: Ereignis.Art): Int? = when {
    !art.istFrist -> null
    art == Ereignis.Art.KUENDIGUNGSSTICHTAG -> kuendigungserinnerung.maxOrNull()
    else -> ablaufbenachrichtigung.maxOrNull()
}
