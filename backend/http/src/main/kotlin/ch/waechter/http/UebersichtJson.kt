package ch.waechter.http

import ch.waechter.fachschicht.Ereignis
import ch.waechter.fachschicht.Kosten
import ch.waechter.fachschicht.Uebersicht
import ch.waechter.fachschicht.Verlaengerung
import ch.waechter.fachschicht.Waehrung
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import java.math.BigDecimal

/** Die Übersicht, wie sie die Startseite bekommt. */
@Serializable
data class UebersichtAntwort(
    val heute: LocalDate,
    val fristen: List<FristAntwort>,
    val ereignisse: List<EreignisAntwort>,
    val kosten: KostenAntwort,
) {
    companion object {
        fun von(u: Uebersicht) = UebersichtAntwort(
            heute = u.heute,
            fristen = u.fristen.map(FristAntwort::von),
            ereignisse = u.ereignisse.map(EreignisAntwort::von),
            kosten = KostenAntwort.von(u.kosten),
        )
    }
}

@Serializable
data class FristAntwort(
    val vertragId: String,
    val name: String,
    val art: Ereignis.Art,
    val datum: LocalDate,
    val tage: Int,
    val dringend: Boolean,
    val verlaengerung: VerlaengerungAntwort?,
    val waehrung: Waehrung,
) {
    companion object {
        fun von(e: Ereignis) =
            FristAntwort(e.vertrag.id, e.vertrag.name, e.art, e.datum, e.tage, e.dringend, e.verlaengerung?.let(VerlaengerungAntwort::von), e.vertrag.waehrung)
    }
}

@Serializable
data class VerlaengerungAntwort(val bis: LocalDate, @Serializable(with = BetragSerializer::class) val kosten: BigDecimal) {
    companion object {
        fun von(v: Verlaengerung) = VerlaengerungAntwort(v.bis, v.kosten)
    }
}

@Serializable
data class EreignisAntwort(
    val vertragId: String,
    val name: String,
    val art: Ereignis.Art,
    val datum: LocalDate,
    val tage: Int,
    val dringend: Boolean,
    @Serializable(with = BetragSerializer::class) val betrag: BigDecimal?,
    val waehrung: Waehrung,
) {
    companion object {
        fun von(e: Ereignis) = EreignisAntwort(e.vertrag.id, e.vertrag.name, e.art, e.datum, e.tage, e.dringend, e.betrag, e.vertrag.waehrung)
    }
}

@Serializable
data class KostenAntwort(
    @Serializable(with = BetragSerializer::class) val monat: BigDecimal,
    @Serializable(with = BetragSerializer::class) val jahr: BigDecimal,
    @Serializable(with = BetragSerializer::class) val subscriptions: BigDecimal,
    @Serializable(with = BetragSerializer::class) val laufzeitvertraege: BigDecimal,
    val anzahlAktiv: Int,
    val umgerechnet: UmgerechnetAntwort,
) {
    companion object {
        fun von(k: Kosten) = KostenAntwort(
            k.monat, k.jahr, k.subscriptions, k.laufzeitvertraege, k.anzahlAktiv,
            UmgerechnetAntwort(k.umgerechnet.monat, k.umgerechnet.subscriptions, k.umgerechnet.laufzeitvertraege),
        )
    }
}

@Serializable
data class UmgerechnetAntwort(val monat: Boolean, val subscriptions: Boolean, val laufzeitvertraege: Boolean)
