package ch.waechter.persistenz

import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.lessEq
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.deleteAll
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import kotlin.time.Instant

private object TotpGeheimnisTabelle : Table("totp_geheimnis") {
    val id = integer("id")
    val geheimnis = text("geheimnis")
    override val primaryKey = PrimaryKey(id)
}

private object SessionTabelle : Table("session") {
    val sessionHash = text("session_hash")
    val gueltigBis = long("gueltig_bis")
    override val primaryKey = PrimaryKey(sessionHash)
}

/** Speichert das TOTP-Geheimnis und die Sessions (ADR-0003). */
class ZugangRepository internal constructor(private val datenbank: Database) {
    fun totpGeheimnis(): String? = transaction(datenbank) {
        TotpGeheimnisTabelle.selectAll().singleOrNull()?.get(TotpGeheimnisTabelle.geheimnis)
    }

    /**
     * Ersetzt das TOTP-Geheimnis und beendet alle Sessions. So sperrt `setup-totp` nach einem verlorenen Handy
     * auch einen Browser aus, der darauf noch angemeldet ist (ADR-0003).
     */
    fun totpGeheimnisSetzen(geheimnis: String) {
        transaction(datenbank) {
            SessionTabelle.deleteAll()
            TotpGeheimnisTabelle.deleteAll()
            TotpGeheimnisTabelle.insert {
                it[id] = 1
                it[TotpGeheimnisTabelle.geheimnis] = geheimnis
            }
        }
    }

    fun sessionAnlegen(sessionHash: String, gueltigBis: Instant) {
        transaction(datenbank) {
            SessionTabelle.insert {
                it[SessionTabelle.sessionHash] = sessionHash
                it[SessionTabelle.gueltigBis] = gueltigBis.epochSeconds
            }
        }
    }

    fun sessionGueltigBis(sessionHash: String): Instant? = transaction(datenbank) {
        SessionTabelle.selectAll().where { SessionTabelle.sessionHash eq sessionHash }.singleOrNull()
            ?.let { Instant.fromEpochSeconds(it[SessionTabelle.gueltigBis]) }
    }

    fun sessionLoeschen(sessionHash: String) {
        transaction(datenbank) { SessionTabelle.deleteWhere { SessionTabelle.sessionHash eq sessionHash } }
    }

    /** Räumt abgelaufene Sessions weg. */
    fun abgelaufeneSessionsLoeschen(jetzt: Instant) {
        transaction(datenbank) { SessionTabelle.deleteWhere { SessionTabelle.gueltigBis lessEq jetzt.epochSeconds } }
    }
}
