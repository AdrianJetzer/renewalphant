package ch.waechter.http

import ch.waechter.benachrichtigung.Benachrichtigungskanaele
import ch.waechter.benachrichtigung.alsBenachrichtigung
import ch.waechter.fachschicht.Einstellungen
import ch.waechter.fachschicht.faelligeBenachrichtigungen
import ch.waechter.persistenz.Datenbank
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.slf4j.LoggerFactory
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Der tägliche Benachrichtigungslauf: verschickt alle fälligen Benachrichtigungen und vermerkt sie im Benachrichtigungsprotokoll.
 * Scheitert der Versand, wird nichts vermerkt, und der nächste Lauf versucht es erneut.
 */
class Benachrichtigungslauf(
    private val uhr: Clock,
    private val datenbank: Datenbank,
    private val benachrichtigungskanaele: Benachrichtigungskanaele,
    private val appUrl: String,
) {
    private val log = LoggerFactory.getLogger(Benachrichtigungslauf::class.java)
    /** Beim Start, zur Versandzeit und nach dem Speichern der Einstellungen können sich Läufe treffen; nichts darf doppelt hinausgehen. */
    private val nurEinLaufZugleich = Mutex()
    /** Weckt den Zeitplan vorzeitig, z. B. nach geänderten Einstellungen. Mehrfaches Wecken zählt einmal. */
    private val wecker = Channel<Unit>(Channel.CONFLATED)

    suspend fun versenden() = nurEinLaufZugleich.withLock {
        val einstellungen = datenbank.einstellungen.lesen()
        val protokoll = datenbank.benachrichtigungsprotokoll.alle()
        val faellig = faelligeBenachrichtigungen(datenbank.vertraege.alle(), heute(einstellungen), einstellungen) { it in protokoll }
        for (f in faellig) {
            try {
                benachrichtigungskanaele.fuer(f.benachrichtigungskanal).senden(f.alsBenachrichtigung(appUrl), einstellungen.benachrichtigung.empfaenger)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                log.warn("{} für Vertrag {} über {} gescheitert, der nächste Lauf versucht es erneut: {}", f.anlass, f.vertrag.id, f.benachrichtigungskanal, e.message)
                continue
            }
            try {
                datenbank.benachrichtigungsprotokoll.eintragen(f.protokolleintraege, uhr.now())
            } catch (e: Exception) {
                // Verschickt, aber nicht vermerkt: Der nächste Lauf schickt sie noch einmal.
                log.error("{} für Vertrag {} über {} verschickt, aber nicht protokolliert; sie kann doppelt ankommen", f.anlass, f.vertrag.id, f.benachrichtigungskanal, e)
            }
        }
    }

    /** Lässt den Zeitplan sofort laufen und die nächste Versandzeit neu berechnen, etwa nach geänderten Einstellungen. */
    fun anstossen() {
        wecker.trySend(Unit)
    }

    /**
     * Läuft beim Start, danach täglich zur Versandzeit in der Zeitzone aus den Einstellungen und sofort, wenn [anstossen] es verlangt.
     * Ein gescheiterter Lauf beendet den Zeitplan nicht; spätestens alle 15 Minuten prüft er, ob die Versandzeit erreicht ist.
     */
    fun zeitplanStarten(scope: CoroutineScope) = scope.launch {
        var naechsterLauf = uhr.now()
        while (true) {
            try {
                if (uhr.now() >= naechsterLauf) {
                    versenden()
                    naechsterLauf = naechsteVersandzeit()
                }
                val geweckt = withTimeoutOrNull(minOf(naechsterLauf - uhr.now(), 15.minutes).coerceAtLeast(1.seconds)) { wecker.receive() }
                if (geweckt != null) naechsterLauf = uhr.now()
                else naechsterLauf = minOf(naechsterLauf, naechsteVersandzeit())
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                log.error("Benachrichtigungslauf gescheitert, nächster Versuch in 15 Minuten", e)
                naechsterLauf = uhr.now() + 15.minutes
                withTimeoutOrNull(15.minutes) { wecker.receive() }
            }
        }
    }

    private fun heute(e: Einstellungen): LocalDate = uhr.now().toLocalDateTime(e.zeitzone).date

    /** Der nächste Zeitpunkt nach jetzt, an dem es in der eingestellten Zeitzone Versandzeit ist. */
    private fun naechsteVersandzeit(): Instant {
        val e = datenbank.einstellungen.lesen()
        val heute = heute(e)
        val heuteVersand = LocalDateTime(heute, e.versandzeit).toInstant(e.zeitzone)
        return if (heuteVersand > uhr.now()) heuteVersand else LocalDateTime(heute.plus(1, DateTimeUnit.DAY), e.versandzeit).toInstant(e.zeitzone)
    }
}
