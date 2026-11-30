package ch.waechter.http

import ch.waechter.fachschicht.Benachrichtigungskanalart
import ch.waechter.fachschicht.Gruppe
import ch.waechter.fachschicht.Kuendigungsadresse
import ch.waechter.fachschicht.Kuendigungsfrist
import ch.waechter.fachschicht.Laufzeitmodell
import ch.waechter.fachschicht.Status
import ch.waechter.fachschicht.Umrechnungskurse
import ch.waechter.fachschicht.Vertrag
import ch.waechter.fachschicht.Waehrung
import ch.waechter.fachschicht.Zahlungsintervall
import ch.waechter.fachschicht.anbieterWebseite
import ch.waechter.fachschicht.auswerten
import ch.waechter.fachschicht.betragVerstoss
import ch.waechter.fachschicht.dauerVerstoss
import ch.waechter.fachschicht.vertragsbeginnVerstoss
import ch.waechter.fachschicht.webseiteVerstoss
import ch.waechter.fachschicht.zahlungsintervallVerstoss
import kotlinx.datetime.LocalDate
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonClassDiscriminator
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import java.math.BigDecimal

/** Ein Vertrag, wie ihn die API ausliefert: erfasste Fakten plus die am Tag [heute] abgeleiteten Werte. */
@Serializable
data class VertragAntwort(
    val id: String,
    val name: String,
    val anbieter: String,
    val notiz: String?,
    val vertragsbeginn: LocalDate,
    @Serializable(with = BetragSerializer::class) val betrag: BigDecimal,
    val waehrung: Waehrung,
    val zahlungsintervall: Zahlungsintervall,
    val laufzeitmodell: LaufzeitmodellAntwort,
    val vertragsnummer: String?,
    val kuendigungsadresse: KuendigungsadresseJson?,
    val benachrichtigungskanaele: List<Benachrichtigungskanalart>?,
    val kuendigung: KuendigungAntwort?,
    val gruppe: Gruppe,
    val status: Status,
    val laufzeitende: LocalDate?,
    val kuendigungsstichtag: LocalDate?,
    val fortschritt: Double?,
    @Serializable(with = BetragSerializer::class) val monatskosten: BigDecimal,
    @Serializable(with = BetragSerializer::class) val monatskostenChf: BigDecimal,
) {
    companion object {
        fun von(v: Vertrag, heute: LocalDate, kurse: Umrechnungskurse): VertragAntwort {
            val auswertung = v.auswerten(heute)
            return VertragAntwort(
                id = v.id,
                name = v.name,
                anbieter = v.anbieter,
                notiz = v.notiz,
                vertragsbeginn = v.vertragsbeginn,
                betrag = v.betrag,
                waehrung = v.waehrung,
                zahlungsintervall = v.zahlungsintervall,
                laufzeitmodell = LaufzeitmodellAntwort.von(v.laufzeitmodell),
                vertragsnummer = v.vertragsnummer,
                kuendigungsadresse = v.kuendigungsadresse?.let { KuendigungsadresseJson(it.post, it.email) },
                // In fester Reihenfolge, damit die Antwort nicht von der Eingabe abhängt.
                benachrichtigungskanaele = v.benachrichtigungskanaele?.sorted(),
                kuendigung = v.kuendigung?.let { KuendigungAntwort(it.kuendigungstermin) },
                gruppe = auswertung.gruppe,
                status = auswertung.status,
                laufzeitende = auswertung.laufzeitende,
                kuendigungsstichtag = auswertung.kuendigungsstichtag,
                fortschritt = auswertung.fortschritt,
                monatskosten = auswertung.monatskosten,
                monatskostenChf = kurse.inChf(auswertung.monatskosten, v.waehrung),
            )
        }
    }
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("art")
sealed interface LaufzeitmodellAntwort {
    @Serializable
    @SerialName("JEDERZEIT_KUENDBAR")
    data object JederzeitKuendbar : LaufzeitmodellAntwort

    @Serializable
    @SerialName("BEFRISTET")
    data class Befristet(val laufzeitMonate: Int) : LaufzeitmodellAntwort

    @Serializable
    @SerialName("AUTOMATISCHE_VERLAENGERUNG")
    data class AutomatischeVerlaengerung(
        val laufzeitMonate: Int,
        val kuendigungsfrist: KuendigungsfristAntwort,
        val verlaengerungsperiodeMonate: Int,
    ) : LaufzeitmodellAntwort

    companion object {
        fun von(modell: Laufzeitmodell): LaufzeitmodellAntwort = when (modell) {
            Laufzeitmodell.JederzeitKuendbar -> JederzeitKuendbar
            is Laufzeitmodell.Befristet -> Befristet(modell.laufzeitMonate)
            is Laufzeitmodell.AutomatischeVerlaengerung -> AutomatischeVerlaengerung(
                laufzeitMonate = modell.laufzeitMonate,
                kuendigungsfrist = KuendigungsfristAntwort(modell.kuendigungsfrist.menge, modell.kuendigungsfrist.einheit),
                verlaengerungsperiodeMonate = modell.verlaengerungsperiodeMonate,
            )
        }
    }
}

@Serializable
data class KuendigungAntwort(val kuendigungstermin: LocalDate)

/** Was der Client beim Kündigen schickt. Ohne Termin gilt bei Laufzeitverträgen das aktuelle Laufzeitende. */
@Serializable
data class KuendigungEingabe(val kuendigungstermin: String? = null)

@Serializable
data class KuendigungsfristAntwort(val menge: Int, val einheit: Kuendigungsfrist.Einheit)

/**
 * Ein Vertrag, wie ihn der Client schickt. Alles ist optional und Zahlen kommen roh an,
 * damit fehlende oder unpassende Angaben als 422 mit Meldung pro Feld zurückkommen statt als unlesbare Anfrage.
 */
@Serializable
data class VertragEingabe(
    val name: String? = null,
    val anbieter: String? = null,
    val notiz: String? = null,
    val vertragsbeginn: String? = null,
    val betrag: JsonPrimitive? = null,
    /** Fehlt sie, gilt CHF. */
    val waehrung: String? = null,
    val zahlungsintervall: String? = null,
    val laufzeitmodell: LaufzeitmodellEingabe? = null,
    /** Fehlt oder null: Standard aus den Einstellungen. Roh gelesen, damit ein falscher Typ eine Meldung ergibt statt 400. */
    val benachrichtigungskanaele: JsonElement? = null,
    val vertragsnummer: String? = null,
    val kuendigungsadresse: KuendigungsadresseJson? = null,
)

/** Die Kündigungsadresse in Antwort und Eingabe. Sind beide leer, gilt sie als nicht erfasst. */
@Serializable
data class KuendigungsadresseJson(val post: String? = null, val email: String? = null)

@Serializable
data class LaufzeitmodellEingabe(
    val art: String? = null,
    val laufzeitMonate: JsonPrimitive? = null,
    val kuendigungsfrist: KuendigungsfristEingabe? = null,
    val verlaengerungsperiodeMonate: JsonPrimitive? = null,
)

@Serializable
data class KuendigungsfristEingabe(
    val menge: JsonPrimitive? = null,
    val einheit: String? = null,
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

    val anbieter = anbieter?.trim()?.takeIf { it.isNotEmpty() }?.let(::anbieterWebseite)
    if (anbieter == null) fehler["anbieter"] = "Bitte einen Anbieter angeben."
    anbieter?.let(::webseiteVerstoss)?.let { fehler["anbieter"] = it }

    val vertragsbeginn = when (val text = vertragsbeginn) {
        null -> null.also { fehler["vertragsbeginn"] = "Bitte den Vertragsbeginn angeben." }
        else -> runCatching { LocalDate.parse(text) }.getOrNull()
            ?: null.also { fehler["vertragsbeginn"] = "Der Vertragsbeginn ist kein gültiges Datum." }
    }
    vertragsbeginn?.let(::vertragsbeginnVerstoss)?.let { fehler["vertragsbeginn"] = it }

    val betrag = when (val zahl = betrag) {
        null -> null.also { fehler["betrag"] = "Bitte einen Betrag angeben." }
        else -> zahl.takeUnless { it.isString }?.content?.toBigDecimalOrNull()
            ?: null.also { fehler["betrag"] = "Der Betrag muss eine Zahl sein." }
    }
    betrag?.let(::betragVerstoss)?.let { fehler["betrag"] = it }

    val waehrung = when (waehrung) {
        null -> Waehrung.CHF
        else -> Waehrung.entries.firstOrNull { it.name == waehrung }
            ?: null.also { fehler["waehrung"] = "Diese Währung gibt es nicht." }
    }

    val zahlungsintervall = when (zahlungsintervall) {
        null -> null.also { fehler["zahlungsintervall"] = "Bitte ein Zahlungsintervall wählen." }
        else -> Zahlungsintervall.entries.firstOrNull { it.name == zahlungsintervall }
            ?: null.also { fehler["zahlungsintervall"] = "Dieses Zahlungsintervall gibt es nicht." }
    }

    val laufzeitmodell = laufzeitmodell.pruefen(fehler)
    if (zahlungsintervall != null && laufzeitmodell != null) {
        zahlungsintervallVerstoss(zahlungsintervall, laufzeitmodell)?.let { fehler["zahlungsintervall"] = it }
    }

    val benachrichtigungskanaele = when (val wert = benachrichtigungskanaele) {
        null, JsonNull -> null
        is JsonArray -> benachrichtigungskanalauswahl(
            wert.map { (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content ?: "" },
            "Bitte mindestens einen Benachrichtigungskanal wählen oder den Standard verwenden.",
        ).onFailure { fehler["benachrichtigungskanaele"] = it.message!! }.getOrNull()
        else -> null.also { fehler["benachrichtigungskanaele"] = "Bitte eine Auswahl an Benachrichtigungskanälen angeben." }
    }

    val kuendigungsadresse = kuendigungsadresse?.let { k ->
        val post = k.post.ohneLeerraum()
        val email = k.email.ohneLeerraum()
        if (email != null && !EMAIL.matches(email)) fehler["kuendigungsadresse.email"] = "Das ist keine gültige E-Mail-Adresse."
        Kuendigungsadresse.aus(post, email)
    }

    if (fehler.isNotEmpty() || name == null || anbieter == null || vertragsbeginn == null ||
        betrag == null || waehrung == null || zahlungsintervall == null || laufzeitmodell == null
    ) {
        return Pruefergebnis.Ungueltig(fehler)
    }

    return Pruefergebnis.Gueltig(
        Vertrag(
            id = id,
            name = name,
            anbieter = anbieter,
            notiz = notiz?.trim()?.takeIf { it.isNotEmpty() },
            benachrichtigungskanaele = benachrichtigungskanaele,
            vertragsnummer = vertragsnummer.ohneLeerraum(),
            kuendigungsadresse = kuendigungsadresse,
            vertragsbeginn = vertragsbeginn,
            betrag = betrag,
            waehrung = waehrung,
            zahlungsintervall = zahlungsintervall,
            laufzeitmodell = laufzeitmodell,
        ),
    )
}

private const val LAUFZEITMODELL = "laufzeitmodell"

/** Prüft das Laufzeitmodell samt den Angaben, die zu seiner Art gehören, und meldet die übrigen als fehl am Platz. */
private fun LaufzeitmodellEingabe?.pruefen(fehler: MutableMap<String, String>): Laufzeitmodell? {
    val eingabe = this
    val vorher = fehler.size
    val modell = when (eingabe?.art) {
        null -> null.also { fehler["$LAUFZEITMODELL.art"] = "Bitte ein Laufzeitmodell wählen." }
        "JEDERZEIT_KUENDBAR" -> {
            if (eingabe.laufzeitMonate != null) {
                fehler["$LAUFZEITMODELL.laufzeitMonate"] = "Eine Laufzeit gibt es nur bei Laufzeitverträgen."
            }
            eingabe.nurBeiAutomatischerVerlaengerung(fehler)
            Laufzeitmodell.JederzeitKuendbar
        }
        "BEFRISTET" -> {
            val laufzeit = eingabe.laufzeitMonate(fehler)
            eingabe.nurBeiAutomatischerVerlaengerung(fehler)
            laufzeit?.let { Laufzeitmodell.Befristet(it) }
        }
        "AUTOMATISCHE_VERLAENGERUNG" -> {
            val laufzeit = eingabe.laufzeitMonate(fehler)
            val frist = eingabe.kuendigungsfrist.pruefen(fehler)
            val periode = monate(
                eingabe.verlaengerungsperiodeMonate, "$LAUFZEITMODELL.verlaengerungsperiodeMonate",
                "Die Verlängerungsperiode", "Bitte eine Verlängerungsperiode angeben.", fehler,
            )
            if (laufzeit != null && frist != null && periode != null) {
                Laufzeitmodell.AutomatischeVerlaengerung(laufzeit, frist, periode)
            } else {
                null
            }
        }
        else -> null.also { fehler["$LAUFZEITMODELL.art"] = "Dieses Laufzeitmodell gibt es nicht." }
    }
    return modell.takeIf { fehler.size == vorher }
}

private fun LaufzeitmodellEingabe.laufzeitMonate(fehler: MutableMap<String, String>) =
    monate(laufzeitMonate, "$LAUFZEITMODELL.laufzeitMonate", "Die Laufzeit", "Bitte eine Laufzeit angeben.", fehler)

private fun LaufzeitmodellEingabe.nurBeiAutomatischerVerlaengerung(fehler: MutableMap<String, String>) {
    if (kuendigungsfrist != null) {
        fehler["$LAUFZEITMODELL.kuendigungsfrist"] = "Eine Kündigungsfrist gibt es nur bei automatischer Verlängerung."
    }
    if (verlaengerungsperiodeMonate != null) {
        fehler["$LAUFZEITMODELL.verlaengerungsperiodeMonate"] = "Eine Verlängerungsperiode gibt es nur bei automatischer Verlängerung."
    }
}

private fun KuendigungsfristEingabe?.pruefen(fehler: MutableMap<String, String>): Kuendigungsfrist? {
    val feld = "$LAUFZEITMODELL.kuendigungsfrist"
    if (this == null) {
        fehler[feld] = "Bitte eine Kündigungsfrist angeben."
        return null
    }
    val einheit = Kuendigungsfrist.Einheit.entries.firstOrNull { it.name == einheit }
    if (einheit == null) fehler["$feld.einheit"] = "Bitte Wochen oder Monate wählen."
    val menge = ganzzahl(menge, "$feld.menge", "Die Kündigungsfrist", "Bitte eine Kündigungsfrist angeben.", fehler)
        ?.takeIf { m -> dauerVerstoss("Die Kündigungsfrist", m, einheit ?: Kuendigungsfrist.Einheit.MONATE)?.also { fehler["$feld.menge"] = it } == null }
    return if (menge != null && einheit != null) Kuendigungsfrist(menge, einheit) else null
}

/** Eine Dauer in Monaten: vorhanden, ganzzahlig, fachlich zulässig. */
private fun monate(
    wert: JsonPrimitive?,
    feld: String,
    bezeichnung: String,
    fehlt: String,
    fehler: MutableMap<String, String>,
): Int? = ganzzahl(wert, feld, bezeichnung, fehlt, fehler)
    ?.takeIf { m -> dauerVerstoss(bezeichnung, m)?.also { fehler[feld] = it } == null }

private fun ganzzahl(wert: JsonPrimitive?, feld: String, bezeichnung: String, fehlt: String, fehler: MutableMap<String, String>): Int? =
    when (wert) {
        null -> null.also { fehler[feld] = fehlt }
        else -> wert.takeUnless { it.isString }?.content?.toIntOrNull()
            ?: null.also { fehler[feld] = "$bezeichnung muss eine ganze Zahl sein." }
    }

@Serializable
data class Fehler(val meldung: String)

@Serializable
data class Validierungsfehler(val fehler: Map<String, String>)

/** Schreibt Beträge (in welcher Währung auch immer) als JSON-Zahl mit zwei Nachkommastellen, ohne Umweg über Double. Nur für Antworten. */
object BetragSerializer : KSerializer<BigDecimal> {
    override val descriptor = PrimitiveSerialDescriptor("Franken", PrimitiveKind.DOUBLE)

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(encoder: Encoder, value: BigDecimal) {
        val text = value.setScale(2).toPlainString()
        (encoder as JsonEncoder).encodeJsonElement(JsonUnquotedLiteral(text))
    }

    override fun deserialize(decoder: Decoder): BigDecimal = error("Nur für Antworten gedacht.")
}

/** Der Anmeldeversuch: Passwort und Code aus der Authenticator-App. */
@Serializable
data class AnmeldungEingabe(val passwort: String, val code: String)
