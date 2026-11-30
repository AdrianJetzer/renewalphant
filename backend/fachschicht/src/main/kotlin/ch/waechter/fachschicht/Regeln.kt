package ch.waechter.fachschicht

import kotlinx.datetime.LocalDate
import java.math.BigDecimal
import java.net.URI

/** Höchster erlaubter Betrag. Schützt vor Tippfehlern und hält Beträge in Rappen speicherbar. */
val HOECHSTBETRAG = BigDecimal("1000000.00")

/** Längste erlaubte Dauer in Monaten (Laufzeit, Verlängerungsperiode, Kündigungsfrist): 100 Jahre. */
const val HOECHSTDAUER_MONATE = 1200

/** Fachliche Regel für den Vertragsbeginn: ein plausibles Datum, damit Fristen berechenbar bleiben. */
fun vertragsbeginnVerstoss(vertragsbeginn: LocalDate): String? =
    if (vertragsbeginn.year !in 1900..2100) "Der Vertragsbeginn muss zwischen 1900 und 2100 liegen." else null

/** Fachliche Regel für den Kündigungstermin: nicht vor dem Vertragsbeginn, nicht nach 2100. */
fun kuendigungsterminVerstoss(kuendigungstermin: LocalDate, vertragsbeginn: LocalDate): String? = when {
    kuendigungstermin < vertragsbeginn -> "Der Kündigungstermin darf nicht vor dem Vertragsbeginn liegen."
    kuendigungstermin.year > 2100 -> "Der Kündigungstermin darf nicht nach 2100 liegen."
    else -> null
}

/** Fachliche Regel beim Bearbeiten: Ein gekündigter Vertrag kann nicht nach seinem Kündigungstermin beginnen. */
fun vertragsbeginnVerstoss(vertragsbeginn: LocalDate, kuendigung: Kuendigung?): String? =
    if (kuendigung != null && kuendigung.kuendigungstermin < vertragsbeginn) {
        "Der Vertragsbeginn darf nicht nach dem Kündigungstermin liegen."
    } else {
        null
    }

/** Fachliche Regel für den Betrag: Die deutsche Meldung, wenn sie verletzt ist, sonst null. */
fun betragVerstoss(betrag: BigDecimal): String? = when {
    betrag.signum() <= 0 -> "Der Betrag muss grösser als 0 sein."
    betrag > HOECHSTBETRAG -> "Der Betrag darf höchstens 1'000'000.00 sein."
    betrag.stripTrailingZeros().scale() > 2 -> "Der Betrag darf höchstens zwei Nachkommastellen haben."
    else -> null
}

/** Fachliche Regel für das Zahlungsintervall: EINMALIG gibt es nur bei befristeten Verträgen. */
fun zahlungsintervallVerstoss(zahlungsintervall: Zahlungsintervall, laufzeitmodell: Laufzeitmodell): String? =
    if (zahlungsintervall == Zahlungsintervall.EINMALIG && laufzeitmodell !is Laufzeitmodell.Befristet) {
        "„Einmalig“ gibt es nur bei befristeten Verträgen."
    } else {
        null
    }

/**
 * Fachliche Regel für eine Dauer (Laufzeit, Verlängerungsperiode, Kündigungsfrist): mehr als 0, höchstens 100 Jahre.
 * [bezeichnung] beginnt die Meldung, z. B. „Die Laufzeit“.
 */
fun dauerVerstoss(bezeichnung: String, menge: Int, einheit: Kuendigungsfrist.Einheit = Kuendigungsfrist.Einheit.MONATE): String? {
    val hoechstens = if (einheit == Kuendigungsfrist.Einheit.WOCHEN) HOECHSTDAUER_MONATE * 52 / 12 else HOECHSTDAUER_MONATE
    return when {
        menge <= 0 -> "$bezeichnung muss grösser als 0 sein."
        menge > hoechstens -> "$bezeichnung darf höchstens 100 Jahre sein."
        else -> null
    }
}

/** Beginnt die Eingabe mit einem Schema (https:, mailto:, javascript: …)? Ein Punkt kommt in Schemas nicht vor, in Hosts schon. */
private val MIT_SCHEMA = Regex("^[A-Za-z][A-Za-z0-9+-]*:")

/** Die Webseite des Anbieters, wie sie gespeichert wird: Fehlt das Schema, gilt https; sonst bleibt die Eingabe, wie sie ist. */
fun anbieterWebseite(eingabe: String): String = if (MIT_SCHEMA.containsMatchIn(eingabe)) eingabe else "https://$eingabe"

/**
 * Fachliche Regel für den Anbieter: Seine Webseite ist eine http- oder https-Adresse mit einem Host wie netflix.com (mit Punkt,
 * damit ein blosser Name wie „Netflix“ nicht als Webseite durchgeht). Andere Schemas (javascript:, mailto:) gelten nicht,
 * damit ein Klick auf den Anbieter nie etwas anderes tut, als eine Webseite zu öffnen.
 */
fun webseiteVerstoss(webseite: String): String? {
    val uri = runCatching { URI(webseite) }.getOrNull()
    val gueltig = uri != null && uri.scheme?.lowercase() in setOf("http", "https") && webseite.none(Char::isWhitespace) &&
        uri.host?.contains('.') == true
    return if (gueltig) null else "Bitte die Webseite des Anbieters angeben, z. B. netflix.com."
}
