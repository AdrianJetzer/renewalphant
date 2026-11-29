package ch.waechter.persistenz

import ch.waechter.fachschicht.Vertrag
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction

private object VertragTabelle : Table("vertrag") {
    val id = text("id")
    val name = text("name")
    val anbieter = text("anbieter")
    override val primaryKey = PrimaryKey(id)
}

/** Liefert der Fachschicht Verträge als Kotlin-Objekte statt Tabellenzeilen. */
class VertragRepository internal constructor(private val datenbank: Database) {
    fun alle(): List<Vertrag> = transaction(datenbank) {
        VertragTabelle.selectAll().map {
            Vertrag(id = it[VertragTabelle.id], name = it[VertragTabelle.name], anbieter = it[VertragTabelle.anbieter])
        }
    }
}
