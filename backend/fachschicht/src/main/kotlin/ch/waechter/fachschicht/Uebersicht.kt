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

/** Ein Tag auf dem Zeitstrahl. Ist [art] ein Kündigungsstichtag oder ein Laufzeitende, ist es zugleich eine Frist. */
data class Ereignis(
    val vertrag: Vertrag,
    val art: Art,
    val datum: LocalDate,
    val tage: Int,
    val dringend: Boolean,
    /** Was passiert, wenn der Kündigungsstichtag verstreicht. Nur bei Kündigungsstichtagen. */
    val verlaengerung: Verlaengerung?,
) {
    enum class Art(val istFrist: Boolean) { KUENDIGUNGSSTICHTAG(true), LAUFZEITENDE(true), KUENDIGUNGSTERMIN(false) }
}

/** Das Laufzeitende nach einer Verlängerung und was sie kostet (Monatskosten × Verlängerungsperiode). */
data class Verlaengerung(val bis: LocalDate, val kosten: BigDecimal)

/** Kosten aller nicht beendeten Verträge, in CHF. */
data class Kosten(
    val monat: BigDecimal,
    val jahr: BigDecimal,
    val subscriptions: BigDecimal,
    val laufzeitvertraege: BigDecimal,
    val anzahlAktiv: Int,
)

/** Dringend ist eine Frist innerhalb der längsten Vorlaufzeit ihrer Art. */
fun uebersicht(vertraege: List<Vertrag>, heute: LocalDate, vorlaufzeiten: Vorlaufzeiten = Vorlaufzeiten()): Uebersicht {
    val ausgewertet = vertraege.map { it to it.auswerten(heute) }.filter { (_, a) -> a.status != Status.BEENDET }
    val alle = ausgewertet.mapNotNull { (v, a) -> v.ereignis(a, heute, vorlaufzeiten) }
        .sortedWith(compareBy({ it.datum }, { it.vertrag.name }))
    val horizont = heute.plus(12, DateTimeUnit.MONTH)
    return Uebersicht(
        heute = heute,
        fristen = alle.filter { it.art.istFrist },
        ereignisse = alle.filter { it.datum <= horizont },
        kosten = kosten(ausgewertet.map { (_, a) -> a }),
    )
}

/** Das nächste Ereignis eines nicht beendeten Vertrags: Kündigungstermin, sonst Kündigungsstichtag bzw. Laufzeitende. */
private fun Vertrag.ereignis(a: Auswertung, heute: LocalDate, vorlaufzeiten: Vorlaufzeiten): Ereignis? {
    fun ereignis(art: Ereignis.Art, datum: LocalDate, verlaengerung: Verlaengerung? = null): Ereignis {
        val tage = heute.daysUntil(datum)
        return Ereignis(this, art, datum, tage, dringend = vorlaufzeiten.dringendBis(art)?.let { tage <= it } == true, verlaengerung)
    }
    val modell = laufzeitmodell
    return when {
        kuendigung != null -> ereignis(Ereignis.Art.KUENDIGUNGSTERMIN, kuendigung.kuendigungstermin)
        a.kuendigungsstichtag != null -> ereignis(Ereignis.Art.KUENDIGUNGSSTICHTAG, a.kuendigungsstichtag, verlaengerung(a))
        modell is Laufzeitmodell.Befristet && a.laufzeitende != null -> ereignis(Ereignis.Art.LAUFZEITENDE, a.laufzeitende)
        else -> null
    }
}

/** Was passiert, wenn der Kündigungsstichtag verstreicht: Nur bei automatischer Verlängerung ohne Kündigung. */
fun Vertrag.verlaengerung(a: Auswertung): Verlaengerung? {
    val modell = laufzeitmodell as? Laufzeitmodell.AutomatischeVerlaengerung ?: return null
    val bis = a.laufzeitendeNachVerlaengerung ?: return null
    return Verlaengerung(bis, kosten = a.monatskosten.multiply(modell.verlaengerungsperiodeMonate.toBigDecimal()))
}

private fun kosten(nichtBeendet: List<Auswertung>): Kosten {
    fun summe(auswahl: List<Auswertung>) = auswahl.fold(BigDecimal("0.00")) { s, a -> s + a.monatskosten }
    val monat = summe(nichtBeendet)
    return Kosten(
        monat = monat,
        jahr = monat.multiply(BigDecimal(12)),
        subscriptions = summe(nichtBeendet.filter { it.gruppe == Gruppe.SUBSCRIPTION }),
        laufzeitvertraege = summe(nichtBeendet.filter { it.gruppe == Gruppe.LAUFZEITVERTRAG }),
        anzahlAktiv = nichtBeendet.count { it.status == Status.AKTIV },
    )
}

/** Bis wie viele Tage vor einer Frist dieser Art sie dringend ist; null, wenn das Ereignis keine Frist ist. */
private fun Vorlaufzeiten.dringendBis(art: Ereignis.Art): Int? = when (art) {
    Ereignis.Art.KUENDIGUNGSSTICHTAG -> kuendigungserinnerung.maxOrNull()
    Ereignis.Art.LAUFZEITENDE -> ablaufbenachrichtigung.maxOrNull()
    Ereignis.Art.KUENDIGUNGSTERMIN -> null
}
