package ch.waechter.persistenz

import org.flywaydb.core.Flyway
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.core.DatabaseConfig
import org.sqlite.SQLiteConfig
import org.sqlite.SQLiteDataSource
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection

/**
 * Die Datenbank der App. Beim Öffnen wird die SQLite-Datei im WAL-Modus eingerichtet (ADR-0002)
 * und per Flyway auf den neuesten Stand gebracht.
 */
class Datenbank(pfad: Path) {
    private val datenbank = verbinden(pfad)

    val vertraege = VertragRepository(datenbank)
    val zugang = ZugangRepository(datenbank)
    val einstellungen = EinstellungenRepository(datenbank)
    val benachrichtigungsprotokoll = BenachrichtigungsprotokollRepository(datenbank)
}

private fun verbinden(pfad: Path): Database {
    pfad.toAbsolutePath().parent?.let(Files::createDirectories)
    val config = SQLiteConfig().apply {
        setJournalMode(SQLiteConfig.JournalMode.WAL)
        enforceForeignKeys(true)
        setBusyTimeout(5_000)
    }
    val dataSource = SQLiteDataSource(config).apply { url = "jdbc:sqlite:${pfad.toAbsolutePath()}" }

    Flyway.configure()
        .dataSource(dataSource)
        .locations("classpath:db/migration")
        .load()
        .migrate()

    return Database.connect(
        dataSource,
        databaseConfig = DatabaseConfig { defaultIsolationLevel = Connection.TRANSACTION_SERIALIZABLE },
    )
}
