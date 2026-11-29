package ch.waechter.fachschicht

/**
 * Platzhalter für einen Vertrag (siehe GLOSSARY.md).
 * Laufzeitmodell, Betrag und die abgeleiteten Werte kommen mit dem Erfassen von Verträgen dazu.
 */
data class Vertrag(
    val id: String,
    val name: String,
    val anbieter: String,
)
