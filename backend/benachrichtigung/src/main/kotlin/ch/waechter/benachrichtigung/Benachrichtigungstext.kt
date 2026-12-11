package ch.waechter.benachrichtigung

import ch.waechter.fachschicht.Anlass
import ch.waechter.fachschicht.Benachrichtigungskanalart
import ch.waechter.fachschicht.FaelligeBenachrichtigung
import ch.waechter.fachschicht.Waehrung
import ch.waechter.fachschicht.Zahlungsintervall
import ch.waechter.fachschicht.verlaengerung
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import java.math.BigDecimal
import java.math.RoundingMode

/** Der Text einer fälligen Benachrichtigung, auf Deutsch und im Schweizer Format, mit Link auf den Vertrag in der App. */
fun FaelligeBenachrichtigung.alsBenachrichtigung(appUrl: String): Benachrichtigung {
    // Steuerzeichen haben in einer Betreffzeile nichts verloren.
    val name = vertrag.name.replace(Regex("\\p{Cntrl}+"), " ")
    val wann = when (tage) {
        0 -> "also heute"
        1 -> "also morgen"
        else -> "also in $tage Tagen"
    }
    val link = "${appUrl.trimEnd('/')}/vertraege/${vertrag.id}"
    return when (anlass) {
        Anlass.KUENDIGUNGSERINNERUNG -> {
            val folgen = vertrag.verlaengerung(auswertung)
                ?.let { "Ohne Kündigung verlängert sich der Vertrag bis ${datum(it.bis)} und kostet dann ${betragMitWaehrung(it.kosten, vertrag.waehrung)} mehr." }
            Benachrichtigung(
                betreff = "Kündigungserinnerung: $name – kündbar bis ${datum(bezugsdatum)}",
                text = listOfNotNull(
                    "$name lässt sich noch bis ${datumLang(bezugsdatum)} kündigen, $wann.",
                    folgen,
                    "Bis dahin muss die Kündigung beim Anbieter (${vertrag.anbieter}) eingegangen sein.",
                    "",
                    "Zum Vertrag: $link",
                ).joinToString("\n"),
                link = link,
            )
        }
        Anlass.ABLAUFBENACHRICHTIGUNG -> Benachrichtigung(
            betreff = "Ablaufbenachrichtigung: $name – läuft aus am ${datum(bezugsdatum)}",
            text = listOf(
                "$name läuft am ${datumLang(bezugsdatum)} aus, $wann.",
                "Eine Kündigung ist nicht nötig. Falls du den Vertrag weiter brauchst, kannst du rechtzeitig neu abschliessen.",
                "",
                "Zum Vertrag: $link",
            ).joinToString("\n"),
            link = link,
        )
        Anlass.ZAHLUNGSERINNERUNG -> {
            val betrag = betragMitWaehrung(vertrag.betrag, vertrag.waehrung)
            Benachrichtigung(
                betreff = "Morgen: $name, $betrag",
                text = listOf(
                    "Morgen, am ${datum(bezugsdatum)}, wird für $name $betrag fällig (${intervall(vertrag.zahlungsintervall)}). $name ist jederzeit kündbar.",
                    "",
                    "Zum Vertrag: $link",
                ).joinToString("\n"),
                link = link,
            )
        }
    }
}

/** Das Zahlungsintervall, wie es im Satz steht: „fällig (monatlich)“. */
private fun intervall(z: Zahlungsintervall) = when (z) {
    Zahlungsintervall.MONATLICH -> "monatlich"
    Zahlungsintervall.QUARTALSWEISE -> "quartalsweise"
    Zahlungsintervall.HALBJAEHRLICH -> "halbjährlich"
    Zahlungsintervall.JAEHRLICH -> "jährlich"
    Zahlungsintervall.EINMALIG -> "einmalig" // nur bei befristeten Verträgen, die keine Zahlungserinnerung bekommen
}

/** Die Test-Benachrichtigung aus den Einstellungen. Sie kommt nicht ins Benachrichtigungsprotokoll. */
fun testBenachrichtigung(art: Benachrichtigungskanalart, appUrl: String) = when (art) {
    Benachrichtigungskanalart.EMAIL -> Benachrichtigung(
        betreff = "Test-E-Mail von Renewalphant",
        text = "Diese E-Mail ist angekommen, der Versand funktioniert also.\n\nZur App: ${appUrl.trimEnd('/')}",
    )
    Benachrichtigungskanalart.PUSH -> Benachrichtigung(
        betreff = "Test-Push von Renewalphant",
        text = "Diese Push-Benachrichtigung ist angekommen, der Versand über ntfy funktioniert also.",
        link = appUrl,
    )
}

/** „13.10.2026“ */
private fun datum(d: LocalDate) = "%02d.%02d.%04d".format(d.day, d.month.ordinal + 1, d.year)

/** „Dienstag, 13.10.2026“ */
private fun datumLang(d: LocalDate) = "${WOCHENTAGE.getValue(d.dayOfWeek)}, ${datum(d)}"

private val WOCHENTAGE = mapOf(
    DayOfWeek.MONDAY to "Montag", DayOfWeek.TUESDAY to "Dienstag", DayOfWeek.WEDNESDAY to "Mittwoch",
    DayOfWeek.THURSDAY to "Donnerstag", DayOfWeek.FRIDAY to "Freitag", DayOfWeek.SATURDAY to "Samstag", DayOfWeek.SUNDAY to "Sonntag",
)

/** „CHF 1'068.00“, „EUR 15.90“: Schweizer Format mit Hochkomma als Tausendertrennzeichen, in der Währung des Vertrags. */
private fun betragMitWaehrung(betrag: BigDecimal, waehrung: Waehrung): String {
    val text = betrag.setScale(2, RoundingMode.HALF_UP).toPlainString()
    val ganz = text.substringBefore('.').reversed().chunked(3).joinToString("'").reversed()
    return "${waehrung.name} $ganz.${text.substringAfter('.')}"
}
