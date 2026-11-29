-- Die Einstellungen: höchstens eine Zeile. Fehlt sie, gelten die Standardwerte der Fachschicht.
CREATE TABLE einstellungen (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    zeitzone TEXT NOT NULL,
    versandzeit TEXT NOT NULL,                       -- HH:MM
    vorlaufzeiten_kuendigungserinnerung TEXT NOT NULL, -- Tage, kommagetrennt, z. B. „30,7“
    vorlaufzeiten_ablaufbenachrichtigung TEXT NOT NULL,
    standard_benachrichtigungskanaele TEXT NOT NULL, -- EMAIL, PUSH, kommagetrennt
    empfaenger_email TEXT,
    ntfy_topic TEXT,
    absender_name TEXT,
    absender_anschrift TEXT
);
