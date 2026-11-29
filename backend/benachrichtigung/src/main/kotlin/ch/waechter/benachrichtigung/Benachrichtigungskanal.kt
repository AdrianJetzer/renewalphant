package ch.waechter.benachrichtigung

/** Was den Nutzer über einen Benachrichtigungskanal erreicht. */
data class Benachrichtigung(
    val betreff: String,
    val text: String,
)

/** Ein Weg, auf dem eine Benachrichtigung den Nutzer erreicht: E-Mail oder Push. */
interface Benachrichtigungskanal {
    suspend fun senden(benachrichtigung: Benachrichtigung)
}

/** Die beiden Benachrichtigungskanäle der App, beim Start hineingegeben. */
class Benachrichtigungskanaele(
    val email: Benachrichtigungskanal,
    val push: Benachrichtigungskanal,
)
