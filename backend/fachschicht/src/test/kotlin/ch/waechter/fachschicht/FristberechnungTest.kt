package ch.waechter.fachschicht

import ch.waechter.fachschicht.Kuendigungsfrist.Einheit.MONATE
import ch.waechter.fachschicht.Kuendigungsfrist.Einheit.WOCHEN
import kotlinx.datetime.LocalDate
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals

/** Seam 2: die Fristberechnung als reine Funktion, tabellengetrieben. */
class FristberechnungTest {

    private fun vertrag(
        vertragsbeginn: String,
        laufzeitmodell: Laufzeitmodell,
        betrag: String = "100.00",
        zahlungsintervall: Zahlungsintervall = Zahlungsintervall.MONATLICH,
    ) = Vertrag(
        id = "v",
        name = "Vertrag",
        anbieter = "Anbieter",
        notiz = null,
        vertragsbeginn = LocalDate.parse(vertragsbeginn),
        betrag = BigDecimal(betrag),
        zahlungsintervall = zahlungsintervall,
        laufzeitmodell = laufzeitmodell,
    )

    private fun automatisch(laufzeitMonate: Int, frist: Int, einheit: Kuendigungsfrist.Einheit, verlaengerungsperiodeMonate: Int = 12) =
        Laufzeitmodell.AutomatischeVerlaengerung(laufzeitMonate, Kuendigungsfrist(frist, einheit), verlaengerungsperiodeMonate)

    private data class Fall(
        val beschreibung: String,
        val vertrag: Vertrag,
        val heute: String,
        val laufzeitende: String?,
        val kuendigungsstichtag: String?,
    )

    @Test
    fun `Laufzeitende und Kündigungsstichtag`() {
        val faelle = listOf(
            Fall(
                "Jahrestag: 13.01.2026 + 12 Monate, 3 Monate Frist",
                vertrag("2026-01-13", automatisch(12, 3, MONATE)), heute = "2026-05-01",
                laufzeitende = "2027-01-13", kuendigungsstichtag = "2026-10-13",
            ),
            Fall(
                "Monatsletzter: 31.05. − 3 Monate → 28.02.",
                vertrag("2026-05-31", automatisch(12, 3, MONATE)), heute = "2026-06-01",
                laufzeitende = "2027-05-31", kuendigungsstichtag = "2027-02-28",
            ),
            Fall(
                "Monatsletzter im Schaltjahr: 31.05. − 3 Monate → 29.02.",
                vertrag("2027-05-31", automatisch(12, 3, MONATE)), heute = "2027-06-01",
                laufzeitende = "2028-05-31", kuendigungsstichtag = "2028-02-29",
            ),
            Fall(
                "Frist in Wochen: 6 Wochen = 42 Tage",
                vertrag("2026-01-13", automatisch(12, 6, WOCHEN)), heute = "2026-05-01",
                laufzeitende = "2027-01-13", kuendigungsstichtag = "2026-12-02",
            ),
            Fall(
                "mehrere verpasste Verlängerungen",
                vertrag("2020-03-01", automatisch(24, 3, MONATE)), heute = "2026-11-29",
                laufzeitende = "2027-03-01", kuendigungsstichtag = "2026-12-01",
            ),
            Fall(
                "Stichtag ist genau heute: noch keine Verlängerung",
                vertrag("2026-01-13", automatisch(12, 3, MONATE)), heute = "2026-10-13",
                laufzeitende = "2027-01-13", kuendigungsstichtag = "2026-10-13",
            ),
            Fall(
                "Stichtag war gestern: verlängert um die Verlängerungsperiode",
                vertrag("2026-01-13", automatisch(12, 3, MONATE)), heute = "2026-10-14",
                laufzeitende = "2028-01-13", kuendigungsstichtag = "2027-10-13",
            ),
            Fall(
                "Verlängerungen rechnen ab Vertragsbeginn, ohne Abdriften am Monatsende",
                vertrag("2026-01-31", automatisch(1, 1, WOCHEN, verlaengerungsperiodeMonate = 1)), heute = "2026-04-20",
                // 31.01. + 3 Monate = 30.04. (nicht 28.02. → 28.03. → 28.04.)
                laufzeitende = "2026-04-30", kuendigungsstichtag = "2026-04-23",
            ),
            Fall(
                "befristet: Laufzeitende ohne Kündigungsstichtag",
                vertrag("2025-12-21", Laufzeitmodell.Befristet(12)), heute = "2026-11-29",
                laufzeitende = "2026-12-21", kuendigungsstichtag = null,
            ),
            Fall(
                "jederzeit kündbar: weder Laufzeitende noch Kündigungsstichtag",
                vertrag("2021-03-12", Laufzeitmodell.JederzeitKuendbar), heute = "2026-11-29",
                laufzeitende = null, kuendigungsstichtag = null,
            ),
        )

        for (fall in faelle) {
            val auswertung = fall.vertrag.auswerten(heute = LocalDate.parse(fall.heute))
            assertEquals(fall.laufzeitende, auswertung.laufzeitende?.toString(), "Laufzeitende – ${fall.beschreibung}")
            assertEquals(fall.kuendigungsstichtag, auswertung.kuendigungsstichtag?.toString(), "Kündigungsstichtag – ${fall.beschreibung}")
        }
    }

    @Test
    fun `Monatskosten, einmalige Zahlungen umgelegt bis zum Laufzeitende`() {
        val faelle = listOf(
            Triple(vertrag("2025-12-21", Laufzeitmodell.Befristet(12), "590.00", Zahlungsintervall.EINMALIG), "2026-06-01", "49.17"),
            Triple(vertrag("2026-03-01", Laufzeitmodell.Befristet(18), "690.00", Zahlungsintervall.EINMALIG), "2026-06-01", "38.33"),
            Triple(vertrag("2025-04-01", automatisch(12, 3, MONATE), "312.00", Zahlungsintervall.JAEHRLICH), "2026-06-01", "26.00"),
            Triple(vertrag("2025-07-01", automatisch(24, 2, MONATE), "39.90", Zahlungsintervall.MONATLICH), "2026-06-01", "39.90"),
        )
        for ((vertrag, heute, monatskosten) in faelle) {
            assertEquals(BigDecimal(monatskosten), vertrag.auswerten(LocalDate.parse(heute)).monatskosten, "$vertrag")
        }
    }

    @Test
    fun `ein befristeter Vertrag ist nach seinem Laufzeitende beendet und kostet nichts mehr`() {
        val boulder = vertrag("2025-12-21", Laufzeitmodell.Befristet(12), "590.00", Zahlungsintervall.EINMALIG)

        assertEquals(Status.AKTIV, boulder.auswerten(LocalDate.parse("2026-12-21")).status)
        val danach = boulder.auswerten(LocalDate.parse("2026-12-22"))
        assertEquals(Status.BEENDET, danach.status)
        assertEquals(BigDecimal("0.00"), danach.monatskosten)
    }

    @Test
    fun `Fortschritt vom vorherigen bis zum nächsten Kündigungsstichtag bzw bis zum Laufzeitende`() {
        val faelle = listOf(
            // 13.01.–13.10.2026 sind 273 Tage, bis 27.05. sind 134 vergangen.
            Triple(vertrag("2026-01-13", automatisch(12, 3, MONATE)), "2026-05-27", 134.0 / 273),
            // Nach Verlängerungen zählt er ab dem vorherigen Kündigungsstichtag: 01.12.2025–01.12.2026 sind 365 Tage.
            Triple(vertrag("2020-03-01", automatisch(24, 3, MONATE)), "2026-11-29", 363.0 / 365),
            // Direkt nach dem verpassten Stichtag beginnt er wieder bei 0: 01.12.2026 → 01.12.2027.
            Triple(vertrag("2020-03-01", automatisch(24, 3, MONATE)), "2026-12-02", 1.0 / 365),
            // Kündigungsfrist länger als die Verlängerungsperiode: 3 Monate Frist, 1 Monat Periode.
            // Laufzeitende 13.04.2027, Stichtag 13.01.2027, vorheriger Stichtag 13.12.2026: 31 Tage, 10 vergangen.
            Triple(vertrag("2026-01-13", automatisch(12, 3, MONATE, verlaengerungsperiodeMonate = 1)), "2026-12-23", 10.0 / 31),
            // Befristet: vom Vertragsbeginn bis zum Laufzeitende, 01.01.2026–01.01.2027 sind 365 Tage.
            Triple(vertrag("2026-01-01", Laufzeitmodell.Befristet(12)), "2026-07-02", 182.0 / 365),
            // Vor dem Vertragsbeginn ist noch nichts vergangen.
            Triple(vertrag("2027-01-01", Laufzeitmodell.Befristet(12)), "2026-07-02", 0.0),
        )
        for ((vertrag, heute, fortschritt) in faelle) {
            assertEquals(fortschritt, vertrag.auswerten(LocalDate.parse(heute)).fortschritt!!, 0.0001, "$vertrag")
        }
        assertEquals(null, vertrag("2021-03-12", Laufzeitmodell.JederzeitKuendbar).auswerten(LocalDate.parse("2026-11-29")).fortschritt)
    }
}
