package ch.waechter.http

import ch.waechter.fachschicht.Gruppe
import ch.waechter.fachschicht.Laufzeitmodell
import ch.waechter.fachschicht.Status
import ch.waechter.fachschicht.Vertrag
import ch.waechter.fachschicht.Zahlungsintervall
import ch.waechter.fachschicht.betragVerstoss
import ch.waechter.fachschicht.zahlungsintervallVerstoss
import ch.waechter.fachschicht.gruppe
import ch.waechter.fachschicht.monatskosten
import ch.waechter.fachschicht.status
import kotlinx.datetime.LocalDate
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import java.math.BigDecimal

/** Ein Vertrag, wie ihn die API ausliefert: erfasste Fakten plus abgeleitete Werte. */
@Serializable
data class VertragAntwort(
    val id: String,
    val name: String,
    val anbieter: String,
    val notiz: String?,
    val vertragsbeginn: String,
    @Serializable(with = FrankenSerializer::class) val betrag: BigDecimal,
    val zahlungsintervall: Zahlungsintervall,
    val laufzeitmodell: LaufzeitmodellJson,
    val gruppe: Gruppe,
    val status: Status,
    @Serializable(with = FrankenSerializer::class) val monatskosten: BigDecimal,
) {
    constructor(v: Vertrag) : this(
        id = v.id,
        name = v.name,
        anbieter = v.anbieter,
        notiz = v.notiz,
        vertragsbeginn = v.vertragsbeginn.toString(),
        betrag = v.betrag,
        zahlungsintervall = v.zahlungsintervall,
        laufzeitmodell = LaufzeitmodellJson(
            art = when (v.laufzeitmodell) {
                Laufzeitmodell.JederzeitKuendbar -> "JEDERZEIT_KUENDBAR"
            },
        ),
        gruppe = v.gruppe,
        status = v.status,
        monatskosten = v.monatskosten,
    )
}

@Serializable
data class LaufzeitmodellJson(val art: String? = null)

/**
 * Ein Vertrag, wie ihn der Client schickt. Alles ist optional, damit fehlende Angaben
 * als 422 mit Meldung pro Feld zurückkommen statt als unlesbare Anfrage.
 */
@Serializable
data class VertragEingabe(
    val name: String? = null,
    val anbieter: String? = null,
    val notiz: String? = null,
    val vertragsbeginn: String? = null,
    val betrag: JsonPrimitive? = null,
    val zahlungsintervall: String? = null,
    val laufzeitmodell: LaufzeitmodellJson? = null,
)

sealed interface Pruefergebnis {
    data class Gueltig(val vertrag: Vertrag) : Pruefergebnis
    data class Ungueltig(val fehler: Map<String, String>) : Pruefergebnis
}

/**
 * Prüft jedes Feld: ob es da und lesbar ist und ob es die fachlichen Regeln einhält.
 * Fehlen andere Angaben, werden die vorhandenen trotzdem geprüft, damit alle Meldungen auf einmal kommen.
 */
fun VertragEingabe.pruefen(id: String): Pruefergebnis {
    val fehler = linkedMapOf<String, String>()

    val name = name?.trim()?.takeIf { it.isNotEmpty() }
    if (name == null) fehler["name"] = "Bitte einen Namen angeben."

    val anbieter = anbieter?.trim()?.takeIf { it.isNotEmpty() }
    if (anbieter == null) fehler["anbieter"] = "Bitte einen Anbieter angeben."

    val vertragsbeginn = when (val text = vertragsbeginn) {
        null -> null.also { fehler["vertragsbeginn"] = "Bitte den Vertragsbeginn angeben." }
        else -> runCatching { LocalDate.parse(text) }.getOrNull()
            ?: null.also { fehler["vertragsbeginn"] = "Der Vertragsbeginn ist kein gültiges Datum." }
    }

    val betrag = when (val zahl = betrag) {
        null -> null.also { fehler["betrag"] = "Bitte einen Betrag angeben." }
        else -> zahl.takeUnless { it.isString }?.content?.toBigDecimalOrNull()
            ?: null.also { fehler["betrag"] = "Der Betrag muss eine Zahl sein." }
    }

    val zahlungsintervall = when (zahlungsintervall) {
        null -> null.also { fehler["zahlungsintervall"] = "Bitte ein Zahlungsintervall wählen." }
        else -> Zahlungsintervall.entries.firstOrNull { it.name == zahlungsintervall }
            ?: null.also { fehler["zahlungsintervall"] = "Dieses Zahlungsintervall gibt es nicht." }
    }

    val laufzeitmodell = when (laufzeitmodell?.art) {
        null -> null.also { fehler["laufzeitmodell.art"] = "Bitte ein Laufzeitmodell wählen." }
        "JEDERZEIT_KUENDBAR" -> Laufzeitmodell.JederzeitKuendbar
        else -> null.also { fehler["laufzeitmodell.art"] = "Dieses Laufzeitmodell gibt es nicht." }
    }

    betrag?.let(::betragVerstoss)?.let { fehler["betrag"] = it }
    if (zahlungsintervall != null && laufzeitmodell != null) {
        zahlungsintervallVerstoss(zahlungsintervall, laufzeitmodell)?.let { fehler["zahlungsintervall"] = it }
    }

    if (fehler.isNotEmpty() || name == null || anbieter == null || vertragsbeginn == null ||
        betrag == null || zahlungsintervall == null || laufzeitmodell == null
    ) {
        return Pruefergebnis.Ungueltig(fehler)
    }

    return Pruefergebnis.Gueltig(
        Vertrag(
            id = id,
            name = name,
            anbieter = anbieter,
            notiz = notiz?.trim()?.takeIf { it.isNotEmpty() },
            vertragsbeginn = vertragsbeginn,
            betrag = betrag,
            zahlungsintervall = zahlungsintervall,
            laufzeitmodell = laufzeitmodell,
        ),
    )
}

@Serializable
data class Fehler(val meldung: String)

@Serializable
data class Validierungsfehler(val fehler: Map<String, String>)

/** Schreibt Frankenbeträge als JSON-Zahl mit zwei Nachkommastellen, ohne Umweg über Double. */
object FrankenSerializer : KSerializer<BigDecimal> {
    override val descriptor = PrimitiveSerialDescriptor("Franken", PrimitiveKind.DOUBLE)

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(encoder: Encoder, value: BigDecimal) {
        val text = value.setScale(2).toPlainString()
        (encoder as JsonEncoder).encodeJsonElement(JsonUnquotedLiteral(text))
    }

    override fun deserialize(decoder: Decoder): BigDecimal = error("Nur für Antworten gedacht.")
}
