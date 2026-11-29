package ch.waechter.persistenz

import ch.waechter.fachschicht.Anlass
import ch.waechter.fachschicht.Benachrichtigungskanalart
import ch.waechter.fachschicht.Protokolleintrag
import kotlinx.datetime.LocalDate
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.insertIgnore
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import kotlin.time.Instant

private object ProtokollTabelle : Table("benachrichtigungsprotokoll") {
    val vertragId = text("vertrag_id")
    val anlass = text("anlass")
    val bezugsdatum = text("bezugsdatum")
    val vorlaufzeit = integer("vorlaufzeit")
    val benachrichtigungskanal = text("benachrichtigungskanal")
    val versendetAm = text("versendet_am")
    override val primaryKey = PrimaryKey(vertragId, anlass, bezugsdatum, vorlaufzeit, benachrichtigungskanal)
}

/** Das Benachrichtigungsprotokoll: welche Benachrichtigungen schon verschickt sind. */
class BenachrichtigungsprotokollRepository internal constructor(private val datenbank: Database) {
    fun alle(): Set<Protokolleintrag> = transaction(datenbank) {
        ProtokollTabelle.selectAll().map {
            Protokolleintrag(
                vertragId = it[ProtokollTabelle.vertragId],
                anlass = Anlass.valueOf(it[ProtokollTabelle.anlass]),
                bezugsdatum = LocalDate.parse(it[ProtokollTabelle.bezugsdatum]),
                vorlaufzeit = it[ProtokollTabelle.vorlaufzeit],
                benachrichtigungskanal = Benachrichtigungskanalart.valueOf(it[ProtokollTabelle.benachrichtigungskanal]),
            )
        }.toSet()
    }

    /** Vermerkt verschickte Benachrichtigungen. Was schon drinsteht, bleibt unverändert. */
    fun eintragen(eintraege: List<Protokolleintrag>, versendetAm: Instant) {
        transaction(datenbank) {
            for (e in eintraege) {
                ProtokollTabelle.insertIgnore {
                    it[vertragId] = e.vertragId
                    it[anlass] = e.anlass.name
                    it[bezugsdatum] = e.bezugsdatum.toString()
                    it[vorlaufzeit] = e.vorlaufzeit
                    it[benachrichtigungskanal] = e.benachrichtigungskanal.name
                    it[ProtokollTabelle.versendetAm] = versendetAm.toString()
                }
            }
        }
    }
}
