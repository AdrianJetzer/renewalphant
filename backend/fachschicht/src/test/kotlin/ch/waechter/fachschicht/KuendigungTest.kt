package ch.waechter.fachschicht

import ch.waechter.fachschicht.Kuendigungsfrist.Einheit.MONATE
import kotlinx.datetime.LocalDate
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals

/** Seam 2: wie eine Kündigung Status, Fristen und Kosten verändert. */
class KuendigungTest {

    private fun vertrag(laufzeitmodell: Laufzeitmodell, kuendigungstermin: String?) = Vertrag(
        id = "v",
        name = "Vertrag",
        anbieter = "Anbieter",
        notiz = null,
        vertragsbeginn = LocalDate.parse("2026-01-13"),
        betrag = BigDecimal("89.00"),
        zahlungsintervall = Zahlungsintervall.MONATLICH,
        laufzeitmodell = laufzeitmodell,
        kuendigung = kuendigungstermin?.let { Kuendigung(LocalDate.parse(it)) },
    )

    private val automatisch = Laufzeitmodell.AutomatischeVerlaengerung(12, Kuendigungsfrist(3, MONATE), 12)

    private data class Fall(
        val beschreibung: String,
        val vertrag: Vertrag,
        val heute: String,
        val status: Status,
        val laufzeitende: String?,
        val kuendigungsstichtag: String?,
        val monatskosten: String,
    )

    @Test
    fun `Status, Fristen und Monatskosten mit und ohne Kündigung`() {
        val faelle = listOf(
            Fall(
                "ohne Kündigung verlängert sich der Vertrag nach dem Kündigungsstichtag",
                vertrag(automatisch, kuendigungstermin = null), heute = "2026-11-29",
                Status.AKTIV, laufzeitende = "2028-01-13", kuendigungsstichtag = "2027-10-13", monatskosten = "89.00",
            ),
            Fall(
                "gekündigt: keine Verlängerung und kein Kündigungsstichtag mehr, Kosten bis zum Kündigungstermin",
                vertrag(automatisch, kuendigungstermin = "2027-01-13"), heute = "2026-11-29",
                Status.GEKUENDIGT, laufzeitende = "2027-01-13", kuendigungsstichtag = null, monatskosten = "89.00",
            ),
            Fall(
                "am Kündigungstermin noch gekündigt",
                vertrag(automatisch, kuendigungstermin = "2027-01-13"), heute = "2027-01-13",
                Status.GEKUENDIGT, laufzeitende = "2027-01-13", kuendigungsstichtag = null, monatskosten = "89.00",
            ),
            Fall(
                "nach dem Kündigungstermin beendet, ohne Monatskosten",
                vertrag(automatisch, kuendigungstermin = "2027-01-13"), heute = "2027-01-14",
                Status.BEENDET, laufzeitende = "2027-01-13", kuendigungsstichtag = null, monatskosten = "0.00",
            ),
            Fall(
                "gekündigt zu einem späteren Laufzeitende: das Laufzeitende der Periode mit dem Kündigungstermin",
                vertrag(automatisch, kuendigungstermin = "2028-01-13"), heute = "2026-05-01",
                Status.GEKUENDIGT, laufzeitende = "2028-01-13", kuendigungsstichtag = null, monatskosten = "89.00",
            ),
            Fall(
                "gekündigte Subscription",
                vertrag(Laufzeitmodell.JederzeitKuendbar, kuendigungstermin = "2026-12-31"), heute = "2026-12-31",
                Status.GEKUENDIGT, laufzeitende = null, kuendigungsstichtag = null, monatskosten = "89.00",
            ),
            Fall(
                "gekündigte Subscription nach dem Kündigungstermin",
                vertrag(Laufzeitmodell.JederzeitKuendbar, kuendigungstermin = "2026-12-31"), heute = "2027-01-01",
                Status.BEENDET, laufzeitende = null, kuendigungsstichtag = null, monatskosten = "0.00",
            ),
            Fall(
                "befristet und vorzeitig gekündigt: endet am Kündigungstermin",
                vertrag(Laufzeitmodell.Befristet(12), kuendigungstermin = "2026-06-30"), heute = "2026-07-01",
                Status.BEENDET, laufzeitende = "2027-01-13", kuendigungsstichtag = null, monatskosten = "0.00",
            ),
        )

        for (fall in faelle) {
            val auswertung = fall.vertrag.auswerten(LocalDate.parse(fall.heute))
            assertEquals(fall.status, auswertung.status, "Status – ${fall.beschreibung}")
            assertEquals(fall.laufzeitende, auswertung.laufzeitende?.toString(), "Laufzeitende – ${fall.beschreibung}")
            assertEquals(fall.kuendigungsstichtag, auswertung.kuendigungsstichtag?.toString(), "Kündigungsstichtag – ${fall.beschreibung}")
            assertEquals(BigDecimal(fall.monatskosten), auswertung.monatskosten, "Monatskosten – ${fall.beschreibung}")
        }
    }

    @Test
    fun `vorgeschlagener Kündigungstermin ist das aktuelle Laufzeitende`() {
        val faelle = listOf(
            Triple("nach verpasstem Kündigungsstichtag das nächste Laufzeitende", vertrag(automatisch, null), "2028-01-13"),
            Triple("befristet: das Laufzeitende", vertrag(Laufzeitmodell.Befristet(12), null), "2027-01-13"),
            Triple("Subscription: keiner", vertrag(Laufzeitmodell.JederzeitKuendbar, null), null),
            Triple("schon gekündigt zu einem späteren Termin: trotzdem das aktuelle", vertrag(automatisch, "2030-01-13"), "2028-01-13"),
        )
        for ((beschreibung, vertrag, vorschlag) in faelle) {
            assertEquals(vorschlag, vertrag.kuendigungsterminVorschlag(LocalDate.parse("2026-11-29"))?.toString(), beschreibung)
        }
    }

    @Test
    fun `Fortschritt nach einer Kündigung`() {
        val heute = LocalDate.parse("2026-07-02")
        assertEquals(null, vertrag(automatisch, "2027-01-13").auswerten(heute).fortschritt, "automatische Verlängerung: kein Kündigungsstichtag mehr")
        // Befristet läuft der Fortschritt bis zum Laufzeitende weiter: 13.01.2026–13.01.2027 sind 365 Tage, 170 vergangen.
        assertEquals(170.0 / 365, vertrag(Laufzeitmodell.Befristet(12), "2026-12-31").auswerten(heute).fortschritt!!, 0.0001)
    }
}
