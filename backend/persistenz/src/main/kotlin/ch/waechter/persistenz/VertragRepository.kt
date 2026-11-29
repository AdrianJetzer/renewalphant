package ch.waechter.persistenz

import ch.waechter.fachschicht.Laufzeitmodell
import ch.waechter.fachschicht.Vertrag
import ch.waechter.fachschicht.Zahlungsintervall
import kotlinx.datetime.LocalDate
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.statements.UpdateBuilder
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import java.math.BigDecimal

private object VertragTabelle : Table("vertrag") {
    val id = text("id")
    val name = text("name")
    val anbieter = text("anbieter")
    val notiz = text("notiz").nullable()
    val vertragsbeginn = text("vertragsbeginn")
    val betragRappen = long("betrag_rappen")
    val zahlungsintervall = text("zahlungsintervall")
    val laufzeitmodell = text("laufzeitmodell")
    override val primaryKey = PrimaryKey(id)
}

/** Liefert der Fachschicht Verträge als Kotlin-Objekte statt Tabellenzeilen. */
class VertragRepository internal constructor(private val datenbank: Database) {
    fun alle(): List<Vertrag> = transaction(datenbank) {
        VertragTabelle.selectAll().map { it.zuVertrag() }
    }

    fun finden(id: String): Vertrag? = transaction(datenbank) {
        VertragTabelle.selectAll().where { VertragTabelle.id eq id }.singleOrNull()?.zuVertrag()
    }

    fun erfassen(vertrag: Vertrag) {
        transaction(datenbank) {
            VertragTabelle.insert {
                it[id] = vertrag.id
                it.fakten(vertrag)
            }
        }
    }

    /** Ersetzt die erfassten Fakten. Liefert false, wenn es den Vertrag nicht gibt. */
    fun ersetzen(vertrag: Vertrag): Boolean = transaction(datenbank) {
        VertragTabelle.update({ VertragTabelle.id eq vertrag.id }) { it.fakten(vertrag) } > 0
    }
}

private fun UpdateBuilder<*>.fakten(v: Vertrag) {
    this[VertragTabelle.name] = v.name
    this[VertragTabelle.anbieter] = v.anbieter
    this[VertragTabelle.notiz] = v.notiz
    this[VertragTabelle.vertragsbeginn] = v.vertragsbeginn.toString()
    this[VertragTabelle.betragRappen] = v.betrag.movePointRight(2).longValueExact()
    this[VertragTabelle.zahlungsintervall] = v.zahlungsintervall.name
    this[VertragTabelle.laufzeitmodell] = when (v.laufzeitmodell) {
        Laufzeitmodell.JederzeitKuendbar -> "JEDERZEIT_KUENDBAR"
    }
}

private fun ResultRow.zuVertrag() = Vertrag(
    id = this[VertragTabelle.id],
    name = this[VertragTabelle.name],
    anbieter = this[VertragTabelle.anbieter],
    notiz = this[VertragTabelle.notiz],
    vertragsbeginn = LocalDate.parse(this[VertragTabelle.vertragsbeginn]),
    betrag = BigDecimal.valueOf(this[VertragTabelle.betragRappen], 2),
    zahlungsintervall = Zahlungsintervall.valueOf(this[VertragTabelle.zahlungsintervall]),
    laufzeitmodell = when (val art = this[VertragTabelle.laufzeitmodell]) {
        "JEDERZEIT_KUENDBAR" -> Laufzeitmodell.JederzeitKuendbar
        else -> error("Unbekanntes Laufzeitmodell in der Datenbank: $art")
    },
)
