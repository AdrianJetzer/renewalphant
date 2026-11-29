package ch.waechter.benachrichtigung

import ch.waechter.fachschicht.Empfaenger
import kotlinx.coroutines.future.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** Wo ntfy läuft und womit die App veröffentlichen darf, aus NTFY_URL und NTFY_TOKEN. */
data class NtfyZugang(val url: String, val token: String?) {
    override fun toString() = "NtfyZugang(url=$url, token=${if (token == null) "keins" else "gesetzt"})"
}

/**
 * Verschickt Benachrichtigungen per Push über ntfy: ein HTTP-POST mit JSON an die Basis-URL, mit Topic aus den Einstellungen.
 * JSON statt Kopfzeilen, damit Umlaute im Titel ohne Umweg ankommen.
 */
class NtfyBenachrichtigungskanal(private val zugang: NtfyZugang) : Benachrichtigungskanal {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()

    @Serializable
    private data class Nachricht(val topic: String, val title: String, val message: String, val click: String? = null, val tags: List<String>)

    override suspend fun senden(benachrichtigung: Benachrichtigung, empfaenger: Empfaenger) {
        val topic = requireNotNull(empfaenger.ntfyTopic) { "Es ist kein ntfy-Topic eingestellt." }
        val inhalt = Json.encodeToString(
            Nachricht(topic, benachrichtigung.betreff, benachrichtigung.text, benachrichtigung.link, tags = listOf("bell")),
        )
        val anfrage = HttpRequest.newBuilder(URI.create(zugang.url.trimEnd('/')))
            .timeout(Duration.ofSeconds(20))
            .header("Content-Type", "application/json")
            .apply { zugang.token?.let { header("Authorization", "Bearer $it") } }
            .POST(HttpRequest.BodyPublishers.ofString(inhalt))
            .build()
        val antwort = http.sendAsync(anfrage, HttpResponse.BodyHandlers.ofString()).await()
        check(antwort.statusCode() in 200..299) { "ntfy antwortete mit ${antwort.statusCode()}: ${antwort.body().take(200)}" }
    }
}
