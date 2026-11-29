# SQLite statt PostgreSQL

Die App speichert ihre Daten in einer SQLite-Datei im WAL-Modus, die in einem Verzeichnis auf dem Server liegt und als Volume in den Container eingebunden ist. So kann sie der Backup-Cronjob auf dem Server direkt lesen (`docs/betrieb.md`). Die Migrationen laufen über Flyway. Die App hat genau einen Nutzer und nur einige Dutzend Verträge. Ein eigener Postgres-Container wäre daher nur zusätzlicher Betriebsaufwand (Updates, `pg_dump`-Backups, ein weiterer Dienst auf dem gemieteten Server), ohne dass er einen Nutzen bringt. Ein Backup bei SQLite heißt dagegen, eine Datei zu kopieren.

## Consequences

- Datumsberechnungen (Laufzeitende, Kündigungsstichtag, Status, Monatskosten) gehören in die Fachschicht und nicht in SQL. In der Datenbank liegen nur die erfassten Fakten.
- Kommen mehrere Nutzer dazu oder werden komplexere Abfragen nötig, ist diese Entscheidung neu zu prüfen.
