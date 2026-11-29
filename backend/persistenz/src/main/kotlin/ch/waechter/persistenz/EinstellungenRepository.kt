package ch.waechter.persistenz

import ch.waechter.fachschicht.Absenderdaten
import ch.waechter.fachschicht.Benachrichtigungseinstellungen
import ch.waechter.fachschicht.Benachrichtigungskanalart
import ch.waechter.fachschicht.Einstellungen
import ch.waechter.fachschicht.Empfaenger
import ch.waechter.fachschicht.Umrechnungskurse
import ch.waechter.fachschicht.Vorlaufzeiten
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.deleteAll
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

private object EinstellungenTabelle : Table("einstellungen") {
    val id = integer("id")
    val zeitzone = text("zeitzone")
    val versandzeit = text("versandzeit")
    val vorlaufzeitenKuendigungserinnerung = text("vorlaufzeiten_kuendigungserinnerung")
    val vorlaufzeitenAblaufbenachrichtigung = text("vorlaufzeiten_ablaufbenachrichtigung")
    val standardBenachrichtigungskanaele = text("standard_benachrichtigungskanaele")
    val empfaengerEmail = text("empfaenger_email").nullable()
    val ntfyTopic = text("ntfy_topic").nullable()
    val absenderName = text("absender_name").nullable()
    val absenderAnschrift = text("absender_anschrift").nullable()
    val kursEurChf = text("kurs_eur_chf").nullable()
    val kursUsdChf = text("kurs_usd_chf").nullable()
    val kurseStand = text("kurse_stand").nullable()
    override val primaryKey = PrimaryKey(id)
}

/** Speichert die Einstellungen. Solange nichts gespeichert ist, liefert es die Standardwerte. */
class EinstellungenRepository internal constructor(private val datenbank: Database) {
    fun lesen(): Einstellungen = transaction(datenbank) {
        EinstellungenTabelle.selectAll().singleOrNull()?.let(::alsEinstellungen)
    } ?: Einstellungen()

    fun speichern(e: Einstellungen) {
        transaction(datenbank) {
            EinstellungenTabelle.deleteAll()
            EinstellungenTabelle.insert {
                it[id] = 1
                it[zeitzone] = e.zeitzone.id
                it[versandzeit] = e.versandzeit.toString()
                it[vorlaufzeitenKuendigungserinnerung] = e.vorlaufzeiten.kuendigungserinnerung.joinToString(",")
                it[vorlaufzeitenAblaufbenachrichtigung] = e.vorlaufzeiten.ablaufbenachrichtigung.joinToString(",")
                it[standardBenachrichtigungskanaele] = e.benachrichtigung.standardBenachrichtigungskanaele.joinToString(",") { k -> k.name }
                it[empfaengerEmail] = e.benachrichtigung.empfaenger.email
                it[ntfyTopic] = e.benachrichtigung.empfaenger.ntfyTopic
                it[absenderName] = e.absenderdaten.name
                it[absenderAnschrift] = e.absenderdaten.anschrift
                it[kursEurChf] = e.umrechnungskurse.eurChf.toPlainString()
                it[kursUsdChf] = e.umrechnungskurse.usdChf.toPlainString()
                it[kurseStand] = e.umrechnungskurse.stand.toString()
            }
        }
    }
}

private fun alsEinstellungen(zeile: ResultRow) = Einstellungen(
    zeitzone = TimeZone.of(zeile[EinstellungenTabelle.zeitzone]),
    versandzeit = LocalTime.parse(zeile[EinstellungenTabelle.versandzeit]),
    vorlaufzeiten = Vorlaufzeiten(
        kuendigungserinnerung = tage(zeile[EinstellungenTabelle.vorlaufzeitenKuendigungserinnerung]),
        ablaufbenachrichtigung = tage(zeile[EinstellungenTabelle.vorlaufzeitenAblaufbenachrichtigung]),
    ),
    benachrichtigung = Benachrichtigungseinstellungen(
        standardBenachrichtigungskanaele = zeile[EinstellungenTabelle.standardBenachrichtigungskanaele].split(',').map(Benachrichtigungskanalart::valueOf).toSet(),
        empfaenger = Empfaenger(zeile[EinstellungenTabelle.empfaengerEmail], zeile[EinstellungenTabelle.ntfyTopic]),
    ),
    absenderdaten = Absenderdaten(zeile[EinstellungenTabelle.absenderName], zeile[EinstellungenTabelle.absenderAnschrift]),
    umrechnungskurse = umrechnungskurse(zeile),
)

/** Vor der Migration gespeicherte Einstellungen haben noch keine Kurse: Dann gelten die Standardwerte. */
private fun umrechnungskurse(zeile: ResultRow): Umrechnungskurse {
    val eurChf = zeile[EinstellungenTabelle.kursEurChf] ?: return Umrechnungskurse()
    val usdChf = zeile[EinstellungenTabelle.kursUsdChf] ?: return Umrechnungskurse()
    val stand = zeile[EinstellungenTabelle.kurseStand] ?: return Umrechnungskurse()
    return Umrechnungskurse(eurChf.toBigDecimal(), usdChf.toBigDecimal(), LocalDate.parse(stand))
}

private fun tage(text: String) = text.split(',').map(String::toInt)
