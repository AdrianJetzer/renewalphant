-- Das TOTP-Geheimnis (ADR-0003). Höchstens eins; setup-totp ersetzt es.
CREATE TABLE totp_geheimnis (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    geheimnis TEXT NOT NULL
);

-- Angemeldete Sessions. Gespeichert ist nur der SHA-256 des Cookie-Werts, nie der Wert selbst.
CREATE TABLE session (
    session_hash TEXT PRIMARY KEY,
    gueltig_bis INTEGER NOT NULL -- Sekunden seit 1970 (UTC)
);
