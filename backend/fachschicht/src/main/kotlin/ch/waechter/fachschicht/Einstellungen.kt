package ch.waechter.fachschicht

import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

/** Die vom Nutzer änderbaren Vorgaben für alle Verträge. Geheimnisse gehören nicht dazu. Die Standardwerte gelten, solange nichts gespeichert ist. */
data class Einstellungen(
    val zeitzone: TimeZone = TimeZone.of("Europe/Zurich"),
    val versandzeit: LocalTime = LocalTime(8, 0),
    val vorlaufzeiten: Vorlaufzeiten = Vorlaufzeiten(),
    val benachrichtigung: Benachrichtigungseinstellungen = Benachrichtigungseinstellungen(),
    val absenderdaten: Absenderdaten = Absenderdaten(),
)

/** Tage vor der Frist, je eine Benachrichtigung. Die längste bestimmt, ab wann eine Frist dringend ist. */
data class Vorlaufzeiten(
    val kuendigungserinnerung: List<Int> = listOf(30, 7),
    val ablaufbenachrichtigung: List<Int> = listOf(30),
)

/** Welcher Benachrichtigungskanal: E-Mail oder Push. Die angebundenen Kanäle selbst stehen im Modul benachrichtigung. */
enum class Benachrichtigungskanalart { EMAIL, PUSH }

data class Benachrichtigungseinstellungen(
    /** Der Standard-Benachrichtigungskanal: eine Auswahl, mindestens einer. */
    val standardBenachrichtigungskanaele: Set<Benachrichtigungskanalart> = setOf(Benachrichtigungskanalart.EMAIL),
    val empfaenger: Empfaenger = Empfaenger(),
)

/** Wohin Benachrichtigungen gehen: eine E-Mail-Adresse und ein ntfy-Topic für Push. */
data class Empfaenger(val email: String? = null, val ntfyTopic: String? = null)

/** Name und Anschrift des Nutzers für das Kündigungsschreiben. */
data class Absenderdaten(val name: String? = null, val anschrift: String? = null)
