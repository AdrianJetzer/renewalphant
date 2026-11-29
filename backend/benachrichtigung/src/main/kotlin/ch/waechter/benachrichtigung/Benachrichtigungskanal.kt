package ch.waechter.benachrichtigung

import ch.waechter.fachschicht.Benachrichtigungskanalart
import ch.waechter.fachschicht.Empfaenger

/** Was den Nutzer über einen Benachrichtigungskanal erreicht. */
data class Benachrichtigung(
    val betreff: String,
    val text: String,
    /** Wohin ein Tippen auf die Benachrichtigung führt, z. B. zum Vertrag in der App. */
    val link: String? = null,
)

/** Ein Weg, auf dem eine Benachrichtigung den Nutzer erreicht: E-Mail oder Push. Wirft, wenn der Versand scheitert. */
interface Benachrichtigungskanal {
    suspend fun senden(benachrichtigung: Benachrichtigung, empfaenger: Empfaenger)
}

/** Die beiden Benachrichtigungskanäle der App, beim Start hineingegeben. */
class Benachrichtigungskanaele(
    val email: Benachrichtigungskanal,
    val push: Benachrichtigungskanal,
) {
    fun fuer(art: Benachrichtigungskanalart): Benachrichtigungskanal = when (art) {
        Benachrichtigungskanalart.EMAIL -> email
        Benachrichtigungskanalart.PUSH -> push
    }
}
