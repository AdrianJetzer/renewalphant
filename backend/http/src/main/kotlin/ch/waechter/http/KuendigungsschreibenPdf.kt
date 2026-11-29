package ch.waechter.http

import ch.waechter.fachschicht.Kuendigungsschreiben
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import java.io.ByteArrayOutputStream

/** Millimeter in PDF-Punkte. */
private fun mm(wert: Float) = wert * 72f / 25.4f

/**
 * Setzt ein Kündigungsschreiben als A4-Brief: Absender oben, Empfänger im Fensterbereich (C5/C6 rechts),
 * dann Datum, Betreff fett, Text, Gruss und Name. Helvetica aus den Standardschriften kann Umlaute, « » und –.
 */
fun Kuendigungsschreiben.alsPdf(): ByteArray = PDDocument().use { dokument ->
    val normal = PDType1Font(Standard14Fonts.FontName.HELVETICA)
    val fett = PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD)
    val groesse = 11f
    val zeilenabstand = groesse * 1.45f
    val seite = PDPage(PDRectangle.A4).also(dokument::addPage)
    val links = mm(25f)
    val breite = seite.mediaBox.width - links - mm(20f)

    PDPageContentStream(dokument, seite).use { inhalt ->
        var y = seite.mediaBox.height - mm(20f)
        fun zeile(text: String, schrift: PDType1Font = normal, x: Float = links) {
            inhalt.beginText()
            inhalt.setFont(schrift, groesse)
            inhalt.newLineAtOffset(x, y)
            inhalt.showText(darstellbar(text, schrift))
            inhalt.endText()
            y -= zeilenabstand
        }
        fun absatz(text: String, schrift: PDType1Font = normal) {
            umbrechen(text, schrift, groesse, breite).forEach { zeile(it, schrift) }
            y -= zeilenabstand
        }

        absender.forEach { zeile(it) }
        // Anschrift des Anbieters rechts im Fenster eines Couverts mit Fenster rechts, wie in der Schweiz üblich;
        // ist der Absender länger, rutscht sie nach unten statt ihn zu überdecken. Ebenso das Datum.
        y = minOf(seite.mediaBox.height - mm(55f), y - zeilenabstand)
        val fenster = links + mm(95f)
        anschriftAnbieter.flatMap { umbrechen(it, normal, groesse, seite.mediaBox.width - fenster - mm(20f)) }.forEach { zeile(it, x = fenster) }
        y = minOf(seite.mediaBox.height - mm(100f), y - zeilenabstand * 2)
        absatz(datum)
        absatz(betreff, fett)
        absatz(anrede)
        absaetze.forEach { absatz(it) }
        absatz(gruss)
        y -= zeilenabstand * 2
        zeile(unterschrift)
    }
    ByteArrayOutputStream().also(dokument::save).toByteArray()
}

/**
 * Ersetzt Zeichen, die die Standardschrift nicht setzen kann (z. B. Emoji, Kyrillisch), durch „?“.
 * Sonst bräche das ganze PDF ab; der kopierbare Text behält sie.
 */
private fun darstellbar(text: String, schrift: PDType1Font): String = buildString {
    var i = 0
    while (i < text.length) {
        val zeichen = text.codePointAt(i)
        val teil = String(Character.toChars(zeichen))
        append(if (runCatching { schrift.encode(teil) }.isSuccess) teil else "?")
        i += Character.charCount(zeichen)
    }
}

/** Bricht an Leerzeichen so um, dass jede Zeile in [breite] passt; ein einzelnes zu langes Wort wird an beliebiger Stelle getrennt. */
private fun umbrechen(text: String, schrift: PDType1Font, groesse: Float, breite: Float): List<String> {
    fun passt(zeile: String) = schrift.getStringWidth(darstellbar(zeile, schrift)) / 1000f * groesse <= breite
    val zeilen = mutableListOf<String>()
    var aktuell = ""
    fun trennen(wort: String): List<String> {
        if (passt(wort)) return listOf(wort)
        val teile = mutableListOf<String>()
        var rest = wort
        while (!passt(rest)) {
            val laenge = (1..rest.length).last { passt(rest.substring(0, it)) }
            teile += rest.substring(0, laenge)
            rest = rest.substring(laenge)
        }
        return teile + rest
    }
    for (wort in text.split(' ').flatMap(::trennen)) {
        val versuch = if (aktuell.isEmpty()) wort else "$aktuell $wort"
        if (passt(versuch) || aktuell.isEmpty()) aktuell = versuch
        else {
            zeilen += aktuell
            aktuell = wort
        }
    }
    if (aktuell.isNotEmpty()) zeilen += aktuell
    return zeilen
}
