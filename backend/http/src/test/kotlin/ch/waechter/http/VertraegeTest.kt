package ch.waechter.http

import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonArray
import kotlin.test.Test
import kotlin.test.assertEquals

class VertraegeTest {
    @Test
    fun `ohne erfasste Verträge ist die Liste der Verträge leer`() = waechterTest {
        val antwort = get("/vertraege")

        assertEquals(HttpStatusCode.OK, antwort.status)
        assertEquals(JsonArray(emptyList()), antwort.json())
    }
}
