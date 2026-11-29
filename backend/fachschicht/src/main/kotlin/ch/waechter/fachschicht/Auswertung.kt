package ch.waechter.fachschicht

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import java.math.BigDecimal
import java.math.RoundingMode

/** Die aus den erfassten Fakten abgeleiteten Werte eines Vertrags an einem bestimmten Tag. */
data class Auswertung(
    val gruppe: Gruppe,
    val status: Status,
    val laufzeitende: LocalDate?,
    val kuendigungsstichtag: LocalDate?,
    /** Das Laufzeitende, falls der Kündigungsstichtag verstreicht. Nur zusammen mit einem Kündigungsstichtag. */
    val laufzeitendeNachVerlaengerung: LocalDate?,
    /**
     * Das nächste Laufzeitende ab heute, an dem sich ein ungekündigter Vertrag mit automatischer Verlängerung verlängert.
     * Sind Kündigungsstichtage schon verpasst, ist das das Ende einer früheren Periode, nicht [laufzeitende].
     */
    val naechstesLaufzeitende: LocalDate?,
    /** Die nächste Zahlung einer Subscription ab heute (heute eingeschlossen). Laufzeitverträge haben keine. */
    val naechsteZahlung: LocalDate?,
    /**
     * Wie viel Zeit bis zum Kündigungsstichtag vergangen ist, gezählt ab dem vorherigen Kündigungsstichtag
     * (in der ersten Periode ab dem Vertragsbeginn). Bei befristeten Verträgen vom Vertragsbeginn bis zum Laufzeitende. 0 bis 1.
     */
    val fortschritt: Double?,
    /** In der Währung des Vertrags, auf zwei Nachkommastellen gerundet. */
    val monatskosten: BigDecimal,
)

/** Berechnet alle abgeleiteten Werte. Reine Funktion: „heute“ kommt von aussen, nie von der Systemuhr. */
fun Vertrag.auswerten(heute: LocalDate): Auswertung {
    val periode = aktuellePeriode(heute)
    val status = when {
        endetAm(periode)?.let { it < heute } == true -> Status.BEENDET
        kuendigung != null -> Status.GEKUENDIGT
        else -> Status.AKTIV
    }
    return Auswertung(
        gruppe = laufzeitmodell.gruppe,
        status = status,
        laufzeitende = periode?.laufzeitende,
        kuendigungsstichtag = periode?.kuendigungsstichtag,
        laufzeitendeNachVerlaengerung = periode?.laufzeitendeNachVerlaengerung,
        naechstesLaufzeitende = periode?.naechstesLaufzeitende,
        naechsteZahlung = if (laufzeitmodell.gruppe == Gruppe.SUBSCRIPTION) naechsteZahlung(heute) else null,
        // Gekündigt gibt es keinen Kündigungsstichtag mehr; befristet läuft der Fortschritt bis zum Laufzeitende weiter.
        fortschritt = periode?.takeIf { kuendigung == null || laufzeitmodell is Laufzeitmodell.Befristet }
            ?.let { fortschritt(von = it.fortschrittAb, bis = it.kuendigungsstichtag ?: it.laufzeitende, heute = heute) },
        monatskosten = if (status == Status.BEENDET) BigDecimal("0.00") else monatskosten(),
    )
}

/**
 * Der Kündigungstermin, den der Nutzer bestätigen kann: bei Laufzeitverträgen das aktuelle Laufzeitende.
 * Eine Subscription hat keins, dort gibt der Nutzer den Termin selbst an.
 */
fun Vertrag.kuendigungsterminVorschlag(heute: LocalDate): LocalDate? =
    copy(kuendigung = null).aktuellePeriode(heute)?.laufzeitende

/** Der Tag, an dem der Vertrag endet: der Kündigungstermin, bei befristeten Verträgen spätestens das Laufzeitende. */
private fun Vertrag.endetAm(periode: Periode?): LocalDate? {
    val termin = kuendigung?.kuendigungstermin
    val laufzeitende = periode?.laufzeitende?.takeIf { laufzeitmodell is Laufzeitmodell.Befristet }
    return listOfNotNull(termin, laufzeitende).minOrNull()
}

/** Die laufende Periode eines Laufzeitvertrags, und ab wann ihr Fortschritt zählt. Gekündigt ohne Kündigungsstichtag. */
private data class Periode(
    val fortschrittAb: LocalDate,
    val laufzeitende: LocalDate,
    val kuendigungsstichtag: LocalDate? = null,
    val laufzeitendeNachVerlaengerung: LocalDate? = null,
    val naechstesLaufzeitende: LocalDate? = null,
)

private fun Vertrag.aktuellePeriode(heute: LocalDate): Periode? = when (val modell = laufzeitmodell) {
    Laufzeitmodell.JederzeitKuendbar -> null
    is Laufzeitmodell.Befristet ->
        Periode(vertragsbeginn, vertragsbeginn.plusMonate(modell.laufzeitMonate))
    is Laufzeitmodell.AutomatischeVerlaengerung -> {
        // Jedes Laufzeitende wird ab dem Vertragsbeginn gerechnet, damit Monatsenden nicht abdriften.
        fun laufzeitende(verlaengerungen: Int) =
            vertragsbeginn.plusMonate(modell.laufzeitMonate + verlaengerungen * modell.verlaengerungsperiodeMonate)

        // Ungekündigt: verlängern, solange der Kündigungsstichtag verpasst ist.
        // Gekündigt: keine Verlängerung mehr, die Periode ist die mit dem Kündigungstermin.
        val termin = kuendigung?.kuendigungstermin
        fun nochVerlaengern(ende: LocalDate) = if (termin != null) ende < termin else ende.minus(modell.kuendigungsfrist) < heute
        var verlaengerungen = 0
        while (nochVerlaengern(laufzeitende(verlaengerungen))) verlaengerungen++
        val ende = laufzeitende(verlaengerungen)
        // Ab dem verpassten Stichtag zählt der Weg zum nächsten. So bleibt die Strecke positiv,
        // auch wenn die Kündigungsfrist länger ist als die Verlängerungsperiode.
        val fortschrittAb = if (verlaengerungen == 0) vertragsbeginn else laufzeitende(verlaengerungen - 1).minus(modell.kuendigungsfrist)
        if (termin != null) {
            Periode(fortschrittAb, ende)
        } else {
            // Nach verpassten Stichtagen stehen die Enden früherer Perioden womöglich noch bevor (bei einer Kündigungsfrist
            // länger als die Verlängerungsperiode sogar mehrere): Das früheste davon ist das nächste Laufzeitende.
            val naechstesLaufzeitende = (0..verlaengerungen).map(::laufzeitende).first { it >= heute }
            Periode(fortschrittAb, ende, ende.minus(modell.kuendigungsfrist), laufzeitende(verlaengerungen + 1), naechstesLaufzeitende)
        }
    }
}

/**
 * Die Zahlungen sind am Vertragsbeginn und danach jedes Zahlungsintervall wieder fällig, jede ab dem Vertragsbeginn gerechnet,
 * damit Monatsenden nicht abdriften. Null bei einmaliger Zahlung, die es nur bei befristeten Verträgen gibt.
 */
private fun Vertrag.naechsteZahlung(heute: LocalDate): LocalDate? {
    val monate = 12 / (zahlungsintervall.zahlungenProJahr ?: return null)
    return generateSequence(0) { n -> n + 1 }.map { n -> vertragsbeginn.plusMonate(n * monate) }.first { zahlung -> zahlung >= heute }
}

/** Monate addieren. Gibt es den Tag im Zielmonat nicht, gilt der Monatsletzte (31.01. + 1 Monat = 28.02.). */
private fun LocalDate.plusMonate(monate: Int) = plus(monate, DateTimeUnit.MONTH)

/** Kündigungsfrist abziehen: Monate auf denselben Kalendertag (sonst Monatsletzter), Wochen als 7 × n Tage. */
private fun LocalDate.minus(frist: Kuendigungsfrist) = when (frist.einheit) {
    Kuendigungsfrist.Einheit.MONATE -> minus(frist.menge, DateTimeUnit.MONTH)
    Kuendigungsfrist.Einheit.WOCHEN -> minus(frist.menge * 7, DateTimeUnit.DAY)
}

private fun fortschritt(von: LocalDate, bis: LocalDate, heute: LocalDate): Double {
    val gesamt = von.daysUntil(bis)
    if (gesamt <= 0) return 1.0
    return (von.daysUntil(heute).toDouble() / gesamt).coerceIn(0.0, 1.0)
}

/** Betrag × Zahlungen pro Jahr / 12. Einmalige Zahlungen werden vom Vertragsbeginn bis zum Laufzeitende umgelegt. */
private fun Vertrag.monatskosten(): BigDecimal {
    val zahlungenProJahr = zahlungsintervall.zahlungenProJahr
    if (zahlungenProJahr != null) {
        return betrag.multiply(zahlungenProJahr.toBigDecimal()).divide(BigDecimal(12), 2, RoundingMode.HALF_UP)
    }
    val modell = laufzeitmodell as? Laufzeitmodell.Befristet
        ?: error("Einmalige Zahlungen gibt es nur bei befristeten Verträgen.")
    return betrag.divide(modell.laufzeitMonate.toBigDecimal(), 2, RoundingMode.HALF_UP)
}
