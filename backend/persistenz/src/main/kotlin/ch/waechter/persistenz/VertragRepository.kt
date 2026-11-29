package ch.waechter.persistenz

import ch.waechter.fachschicht.Benachrichtigungskanalart
import ch.waechter.fachschicht.Kuendigung
import ch.waechter.fachschicht.Kuendigungsadresse
import ch.waechter.fachschicht.Kuendigungsfrist
import ch.waechter.fachschicht.Laufzeitmodell
import ch.waechter.fachschicht.Vertrag
import ch.waechter.fachschicht.Waehrung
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
    /** Hundertstel der Währung des Vertrags (Rappen, Cent). */
    val betragRappen = long("betrag_rappen")
    val waehrung = text("waehrung")
    val zahlungsintervall = text("zahlungsintervall")
    val laufzeitmodell = text("laufzeitmodell")
    val laufzeitMonate = integer("laufzeit_monate").nullable()
    val kuendigungsfristMenge = integer("kuendigungsfrist_menge").nullable()
    val kuendigungsfristEinheit = text("kuendigungsfrist_einheit").nullable()
    val verlaengerungsperiodeMonate = integer("verlaengerungsperiode_monate").nullable()
    val kuendigungstermin = text("kuendigungstermin").nullable()
    val benachrichtigungskanaele = text("benachrichtigungskanaele").nullable()
    val vertragsnummer = text("vertragsnummer").nullable()
    val kuendigungsadressePost = text("kuendigungsadresse_post").nullable()
    val kuendigungsadresseEmail = text("kuendigungsadresse_email").nullable()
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
    this[VertragTabelle.waehrung] = v.waehrung.name
    this[VertragTabelle.zahlungsintervall] = v.zahlungsintervall.name
    val modell = v.laufzeitmodell
    this[VertragTabelle.laufzeitmodell] = when (modell) {
        Laufzeitmodell.JederzeitKuendbar -> "JEDERZEIT_KUENDBAR"
        is Laufzeitmodell.Befristet -> "BEFRISTET"
        is Laufzeitmodell.AutomatischeVerlaengerung -> "AUTOMATISCHE_VERLAENGERUNG"
    }
    this[VertragTabelle.laufzeitMonate] = when (modell) {
        Laufzeitmodell.JederzeitKuendbar -> null
        is Laufzeitmodell.Befristet -> modell.laufzeitMonate
        is Laufzeitmodell.AutomatischeVerlaengerung -> modell.laufzeitMonate
    }
    val automatisch = modell as? Laufzeitmodell.AutomatischeVerlaengerung
    this[VertragTabelle.kuendigungsfristMenge] = automatisch?.kuendigungsfrist?.menge
    this[VertragTabelle.kuendigungsfristEinheit] = automatisch?.kuendigungsfrist?.einheit?.name
    this[VertragTabelle.verlaengerungsperiodeMonate] = automatisch?.verlaengerungsperiodeMonate
    this[VertragTabelle.kuendigungstermin] = v.kuendigung?.kuendigungstermin?.toString()
    this[VertragTabelle.benachrichtigungskanaele] = v.benachrichtigungskanaele?.joinToString(",") { it.name }
    this[VertragTabelle.vertragsnummer] = v.vertragsnummer
    this[VertragTabelle.kuendigungsadressePost] = v.kuendigungsadresse?.post
    this[VertragTabelle.kuendigungsadresseEmail] = v.kuendigungsadresse?.email
}

private fun ResultRow.zuVertrag() = Vertrag(
    id = this[VertragTabelle.id],
    name = this[VertragTabelle.name],
    anbieter = this[VertragTabelle.anbieter],
    notiz = this[VertragTabelle.notiz],
    vertragsbeginn = LocalDate.parse(this[VertragTabelle.vertragsbeginn]),
    betrag = BigDecimal.valueOf(this[VertragTabelle.betragRappen], 2),
    waehrung = Waehrung.valueOf(this[VertragTabelle.waehrung]),
    zahlungsintervall = Zahlungsintervall.valueOf(this[VertragTabelle.zahlungsintervall]),
    laufzeitmodell = zuLaufzeitmodell(),
    kuendigung = this[VertragTabelle.kuendigungstermin]?.let { Kuendigung(LocalDate.parse(it)) },
    benachrichtigungskanaele = this[VertragTabelle.benachrichtigungskanaele]?.split(',')?.map(Benachrichtigungskanalart::valueOf)?.toSet(),
    vertragsnummer = this[VertragTabelle.vertragsnummer],
    kuendigungsadresse = Kuendigungsadresse.aus(this[VertragTabelle.kuendigungsadressePost], this[VertragTabelle.kuendigungsadresseEmail]),
)

private fun ResultRow.zuLaufzeitmodell(): Laufzeitmodell = when (val art = this[VertragTabelle.laufzeitmodell]) {
    "JEDERZEIT_KUENDBAR" -> Laufzeitmodell.JederzeitKuendbar
    "BEFRISTET" -> Laufzeitmodell.Befristet(laufzeitMonate = this[VertragTabelle.laufzeitMonate]!!)
    "AUTOMATISCHE_VERLAENGERUNG" -> Laufzeitmodell.AutomatischeVerlaengerung(
        laufzeitMonate = this[VertragTabelle.laufzeitMonate]!!,
        kuendigungsfrist = Kuendigungsfrist(
            menge = this[VertragTabelle.kuendigungsfristMenge]!!,
            einheit = Kuendigungsfrist.Einheit.valueOf(this[VertragTabelle.kuendigungsfristEinheit]!!),
        ),
        verlaengerungsperiodeMonate = this[VertragTabelle.verlaengerungsperiodeMonate]!!,
    )
    else -> error("Unbekanntes Laufzeitmodell in der Datenbank: $art")
}
