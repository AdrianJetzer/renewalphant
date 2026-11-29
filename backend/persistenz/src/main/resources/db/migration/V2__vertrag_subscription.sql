-- V1 war ein Platzhalter ohne Daten. Die Tabelle wird mit den erfassten Fakten neu angelegt.
DROP TABLE vertrag;

CREATE TABLE vertrag (
    id                 TEXT    PRIMARY KEY,
    name               TEXT    NOT NULL,
    anbieter           TEXT    NOT NULL,
    notiz              TEXT,
    vertragsbeginn     TEXT    NOT NULL,
    betrag_rappen      INTEGER NOT NULL,
    zahlungsintervall  TEXT    NOT NULL,
    laufzeitmodell     TEXT    NOT NULL
);
