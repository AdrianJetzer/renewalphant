package ch.waechter.http

import ch.waechter.persistenz.ZugangRepository
import com.password4j.Argon2Function
import com.password4j.Password
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** So lange gilt eine Session ab der Anmeldung (ADR-0003). */
val SESSION_DAUER = 30.days

/**
 * Anmeldung mit Passwort und Code, die Sessions und die Sperre gegen Raten (ADR-0003).
 * Es gibt genau einen Nutzer, darum ist auch die Sperre eine einzige, nicht eine pro Adresse.
 */
class Zugang(
    private val uhr: Clock,
    private val passwortHash: String,
    private val repository: ZugangRepository,
    private val zufall: SecureRandom = SecureRandom(),
) {
    sealed interface Ergebnis {
        data class Angemeldet(val session: String) : Ergebnis
        data object PasswortOderCodeFalsch : Ergebnis
        data class Gesperrt(val nochFuer: Duration) : Ergebnis
    }

    private val sperre = Sperre()
    /** Der zuletzt verwendete 30-Sekunden-Schritt: Jeder Code gilt nur einmal. */
    private var letzterSchritt = Long.MIN_VALUE

    /** Prüft Passwort und Code. Gesperrt wird nichts geprüft, auch kein richtiges Passwort. */
    @Synchronized
    fun anmelden(passwort: String, code: String): Ergebnis {
        val jetzt = uhr.now()
        sperre.verbleibend(jetzt)?.let { return Ergebnis.Gesperrt(it) }

        val schritt = passendenSchrittFinden(code, jetzt)
        if (!passwortStimmt(passwort) || schritt == null) {
            sperre.fehlversuch(jetzt)
            return Ergebnis.PasswortOderCodeFalsch
        }
        sperre.zuruecksetzen()
        letzterSchritt = schritt
        repository.abgelaufeneSessionsLoeschen(jetzt)
        val session = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(zufall::nextBytes))
        repository.sessionAnlegen(hash(session), jetzt + SESSION_DAUER)
        return Ergebnis.Angemeldet(session)
    }

    fun istGueltig(session: String): Boolean =
        repository.sessionGueltigBis(hash(session))?.let { uhr.now() < it } == true

    fun abmelden(session: String) {
        repository.sessionLoeschen(hash(session))
    }

    private fun passwortStimmt(passwort: String): Boolean =
        runCatching { Password.check(passwort, passwortHash).with(Argon2Function.getInstanceFromHash(passwortHash)) }.getOrDefault(false)

    /** Der Schritt, zu dem der Code passt: der aktuelle oder einer daneben, damit Uhren leicht abweichen dürfen. */
    private fun passendenSchrittFinden(code: String, jetzt: Instant): Long? {
        val geheimnis = repository.totpGeheimnis() ?: return null
        val aktuell = Totp.schritt(jetzt)
        return (aktuell - 1..aktuell + 1).firstOrNull { it > letzterSchritt && MessageDigest.isEqual(Totp.code(geheimnis, it).toByteArray(), code.toByteArray()) }
    }

    /** Gespeichert wird nur der Hash, damit ein Blick in die Datenbank keine Session verrät. */
    private fun hash(session: String): String =
        MessageDigest.getInstance("SHA-256").digest(session.toByteArray()).joinToString("") { "%02x".format(it) }
}

/** Ab dem fünften Fehlversuch gesperrt: erst 1 Minute, mit jedem weiteren doppelt so lange, höchstens 1 Stunde. */
private class Sperre {
    private var fehlversuche = 0
    private var gesperrtBis: Instant? = null

    fun verbleibend(jetzt: Instant): Duration? = gesperrtBis?.let { it - jetzt }?.takeIf { it.isPositive() }

    fun fehlversuch(jetzt: Instant) {
        fehlversuche++
        if (fehlversuche >= ERLAUBTE_FEHLVERSUCHE) {
            val dauer = 1.minutes * (1L shl minOf(fehlversuche - ERLAUBTE_FEHLVERSUCHE, 6)).toInt()
            gesperrtBis = jetzt + minOf(dauer, HOECHSTENS)
        }
    }

    fun zuruecksetzen() {
        fehlversuche = 0
        gesperrtBis = null
    }

    companion object {
        const val ERLAUBTE_FEHLVERSUCHE = 5
        val HOECHSTENS = 1.hours
    }
}
