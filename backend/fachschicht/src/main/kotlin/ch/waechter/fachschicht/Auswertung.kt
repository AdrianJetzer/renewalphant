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
    /**
     * Wie viel Zeit bis zum Kündigungsstichtag vergangen ist, gezählt ab dem vorherigen Kündigungsstichtag
     * (in der ersten Periode ab dem Vertragsbeginn). Bei befristeten Verträgen vom Vertragsbeginn bis zum Laufzeitende. 0 bis 1.
     */
    val fortschritt: Double?,
    /** In CHF, auf Rappen gerundet. */
    val monatskosten: BigDecimal,
)

/** Berechnet alle abgeleiteten Werte. Reine Funktion: „heute“ kommt von aussen, nie von der Systemuhr. */
fun Vertrag.auswerten(heute: LocalDate): Auswertung {
    val periode = aktuellePeriode(heute)
    val status = when {
        laufzeitmodell is Laufzeitmodell.Befristet && periode!!.laufzeitende < heute -> Status.BEENDET
        else -> Status.AKTIV
    }
    return Auswertung(
        gruppe = laufzeitmodell.gruppe,
        status = status,
        laufzeitende = periode?.laufzeitende,
        kuendigungsstichtag = periode?.kuendigungsstichtag,
        fortschritt = periode?.let { fortschritt(von = it.fortschrittAb, bis = it.kuendigungsstichtag ?: it.laufzeitende, heute = heute) },
        monatskosten = if (status == Status.BEENDET) BigDecimal("0.00") else monatskosten(),
    )
}

/** Die laufende Periode eines Laufzeitvertrags, und ab wann ihr Fortschritt zählt. */
private data class Periode(val fortschrittAb: LocalDate, val laufzeitende: LocalDate, val kuendigungsstichtag: LocalDate?)

private fun Vertrag.aktuellePeriode(heute: LocalDate): Periode? = when (val modell = laufzeitmodell) {
    Laufzeitmodell.JederzeitKuendbar -> null
    is Laufzeitmodell.Befristet ->
        Periode(vertragsbeginn, vertragsbeginn.plusMonate(modell.laufzeitMonate), kuendigungsstichtag = null)
    is Laufzeitmodell.AutomatischeVerlaengerung -> {
        // Jedes Laufzeitende wird ab dem Vertragsbeginn gerechnet, damit Monatsenden nicht abdriften.
        fun laufzeitende(verlaengerungen: Int) =
            vertragsbeginn.plusMonate(modell.laufzeitMonate + verlaengerungen * modell.verlaengerungsperiodeMonate)

        var verlaengerungen = 0
        while (laufzeitende(verlaengerungen).minus(modell.kuendigungsfrist) < heute) verlaengerungen++
        val ende = laufzeitende(verlaengerungen)
        // Ab dem verpassten Stichtag zählt der Weg zum nächsten. So bleibt die Strecke positiv,
        // auch wenn die Kündigungsfrist länger ist als die Verlängerungsperiode.
        val fortschrittAb = if (verlaengerungen == 0) vertragsbeginn else laufzeitende(verlaengerungen - 1).minus(modell.kuendigungsfrist)
        Periode(fortschrittAb, ende, ende.minus(modell.kuendigungsfrist))
    }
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
