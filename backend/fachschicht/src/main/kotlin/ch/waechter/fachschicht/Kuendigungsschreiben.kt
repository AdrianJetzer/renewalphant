package ch.waechter.fachschicht

import kotlinx.datetime.LocalDate

/**
 * Ein versandfertiges Kündigungsschreiben, gegliedert wie ein Brief. Daraus entstehen Text und PDF mit demselben Inhalt.
 * Die App speichert es nicht.
 */
data class Kuendigungsschreiben(
    val absender: List<String>,
    /** Wohin der Brief geht: die Kündigungsadresse, sonst der Anbieter. */
    val anschriftAnbieter: List<String>,
    /** „Zürich, 27. September 2026“; ohne erkennbaren Ort nur das Datum. */
    val datum: String,
    val betreff: String,
    val anrede: String,
    val absaetze: List<String>,
    val gruss: String,
    val unterschrift: String,
) {
    /** Als kopierbarer Text: die Blöcke durch Leerzeilen getrennt. */
    fun alsText(): String = listOf(
        absender.joinToString("\n"),
        anschriftAnbieter.joinToString("\n"),
        datum,
        betreff,
        anrede,
        *absaetze.toTypedArray(),
        gruss,
        unterschrift,
    ).joinToString("\n\n") + "\n"
}

/**
 * Das Kündigungsschreiben für diesen Vertrag, oder null, wenn Name oder Anschrift in den Absenderdaten fehlen.
 * Gekündigt wird fristgerecht zum erfassten Kündigungstermin, sonst zum aktuellen Laufzeitende, hilfsweise zum
 * nächstmöglichen Zeitpunkt. Ein befristeter Vertrag endet ohnehin: dort heisst es „zum Ende der Laufzeit“.
 * Eine Subscription ohne Kündigungstermin wird zum nächstmöglichen Zeitpunkt gekündigt.
 */
fun Vertrag.kuendigungsschreiben(absenderdaten: Absenderdaten, heute: LocalDate): Kuendigungsschreiben? {
    val name = absenderdaten.name ?: return null
    val anschrift = absenderdaten.anschrift ?: return null
    val erfasst = kuendigung?.kuendigungstermin
    val laufzeitende = auswerten(heute).laufzeitende
    val nummer = vertragsnummer?.let { " mit der Vertragsnummer $it" } ?: ""
    val zeitpunkt = when {
        erfasst != null -> "fristgerecht zum ${datumKurz(erfasst)}, hilfsweise zum nächstmöglichen Zeitpunkt"
        laufzeitende == null -> "zum nächstmöglichen Zeitpunkt"
        laufzeitmodell is Laufzeitmodell.Befristet -> "zum Ende der Laufzeit am ${datumKurz(laufzeitende)}"
        else -> "fristgerecht zum ${datumKurz(laufzeitende)}, hilfsweise zum nächstmöglichen Zeitpunkt"
    }
    val adresse = kuendigungsadresse
    return Kuendigungsschreiben(
        absender = listOf(name) + zeilen(anschrift),
        anschriftAnbieter = (adresse?.post?.let(::zeilen) ?: listOf(anbieter)) + listOfNotNull(adresse?.email?.let { "per E-Mail an $it" }),
        datum = listOfNotNull(ort(anschrift), datumLang(heute)).joinToString(", "),
        betreff = listOfNotNull("Kündigung ${this.name}", vertragsnummer?.let { "Vertragsnummer $it" }).joinToString(", "),
        anrede = "Sehr geehrte Damen und Herren",
        absaetze = listOf(
            "Hiermit kündige ich meinen Vertrag «${this.name}»$nummer $zeitpunkt.",
            "Bitte bestätigen Sie mir die Kündigung und das Vertragsende schriftlich.",
        ),
        gruss = "Freundliche Grüsse",
        unterschrift = name,
    )
}

private fun zeilen(text: String) = text.lines().map(String::trim).filter(String::isNotEmpty)

/** Der Ort aus der letzten Zeile der Anschrift, wenn sie mit einer Postleitzahl beginnt: „8001 Zürich“ → „Zürich“. */
private fun ort(anschrift: String) = zeilen(anschrift).lastOrNull()?.let { Regex("""^\d{4,5}\s+(.+)$""").find(it)?.groupValues?.get(1) }

/** „13.01.2027“ */
private fun datumKurz(d: LocalDate) = "%02d.%02d.%04d".format(d.day, d.month.ordinal + 1, d.year)

/** „27. September 2026“, wie im Briefkopf üblich. */
private fun datumLang(d: LocalDate) = "${d.day}. ${MONATE[d.month.ordinal]} ${d.year}"

private val MONATE = listOf(
    "Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember",
)
