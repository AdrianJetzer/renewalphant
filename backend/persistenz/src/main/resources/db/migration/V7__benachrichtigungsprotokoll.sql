-- Verschickte Benachrichtigungen. Was hier steht, geht nie ein zweites Mal hinaus.
CREATE TABLE benachrichtigungsprotokoll (
    vertrag_id TEXT NOT NULL REFERENCES vertrag (id) ON DELETE CASCADE,
    anlass TEXT NOT NULL,
    bezugsdatum TEXT NOT NULL,
    vorlaufzeit INTEGER NOT NULL,
    benachrichtigungskanal TEXT NOT NULL,
    versendet_am TEXT NOT NULL,
    PRIMARY KEY (vertrag_id, anlass, bezugsdatum, vorlaufzeit, benachrichtigungskanal)
);
