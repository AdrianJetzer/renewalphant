package ch.waechter.benachrichtigung

import ch.waechter.fachschicht.Empfaenger
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** Prüft den Adapter gegen einen kleinen HTTP-Server, der sich wie ntfy verhält. */
class NtfyBenachrichtigungskanalTest {
    private class Anfrage(val pfad: String, val autorisierung: String?, val inhalt: String)

    private fun mitServer(status: Int = 200, block: suspend (url: String, anfragen: List<Anfrage>) -> Unit) {
        val anfragen = mutableListOf<Anfrage>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { austausch ->
                anfragen += Anfrage(austausch.requestURI.path, austausch.requestHeaders.getFirst("Authorization"), austausch.requestBody.readAllBytes().decodeToString())
                val antwort = """{"fehler":"nein"}""".toByteArray()
                austausch.sendResponseHeaders(status, antwort.size.toLong())
                austausch.responseBody.use { it.write(antwort) }
            }
            start()
        }
        try {
            runBlocking { block("http://127.0.0.1:${server.address.port}/", anfragen) }
        } finally {
            server.stop(0)
        }
    }

    private val benachrichtigung = Benachrichtigung(
        betreff = "Kündigungserinnerung: Fitnesspark – kündbar bis 13.10.2026",
        text = "Fitnesspark lässt sich noch bis Dienstag, 13.10.2026 kündigen.",
        link = "https://waechter.test/vertraege/1",
    )

    @Test
    fun `veröffentlicht Titel, Text und Link als JSON an das Topic, mit Token`() = mitServer { url, anfragen ->
        NtfyBenachrichtigungskanal(NtfyZugang(url, token = "tk_geheim")).senden(benachrichtigung, Empfaenger(ntfyTopic = "waechter-anna"))

        val anfrage = anfragen.single()
        assertEquals("/", anfrage.pfad)
        assertEquals("Bearer tk_geheim", anfrage.autorisierung)
        val json = Json.parseToJsonElement(anfrage.inhalt).jsonObject
        assertEquals("waechter-anna", json.getValue("topic").jsonPrimitive.content)
        assertEquals(benachrichtigung.betreff, json.getValue("title").jsonPrimitive.content)
        assertEquals(benachrichtigung.text, json.getValue("message").jsonPrimitive.content)
        assertEquals(benachrichtigung.link, json.getValue("click").jsonPrimitive.content)
    }

    @Test
    fun `ohne Token geht die Anfrage ohne Autorisierung hinaus`() = mitServer { url, anfragen ->
        NtfyBenachrichtigungskanal(NtfyZugang(url, token = null)).senden(benachrichtigung, Empfaenger(ntfyTopic = "waechter-anna"))

        assertNull(anfragen.single().autorisierung)
    }

    @Test
    fun `antwortet ntfy mit einem Fehler, scheitert der Versand`() = mitServer(status = 403) { url, _ ->
        val fehler = assertFailsWith<IllegalStateException> {
            NtfyBenachrichtigungskanal(NtfyZugang(url, token = "falsch")).senden(benachrichtigung, Empfaenger(ntfyTopic = "waechter-anna"))
        }
        assertContains(fehler.message!!, "403")
    }

    @Test
    fun `ohne ntfy-Topic scheitert der Versand, bevor etwas hinausgeht`() = mitServer { url, anfragen ->
        assertFailsWith<IllegalArgumentException> {
            NtfyBenachrichtigungskanal(NtfyZugang(url, token = null)).senden(benachrichtigung, Empfaenger(email = "anna@example.ch"))
        }
        assertEquals(emptyList(), anfragen.map { it.pfad })
    }
}
