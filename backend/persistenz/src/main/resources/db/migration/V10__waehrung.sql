-- Jeder Vertrag hat eine Währung; bestehende Verträge sind in CHF.
ALTER TABLE vertrag ADD COLUMN waehrung TEXT NOT NULL DEFAULT 'CHF';

-- Umrechnungskurse für die Summen, als Dezimaltext (z. B. „0.93“). Fehlen sie, gelten die Standardwerte der Fachschicht.
ALTER TABLE einstellungen ADD COLUMN kurs_eur_chf TEXT;
ALTER TABLE einstellungen ADD COLUMN kurs_usd_chf TEXT;
ALTER TABLE einstellungen ADD COLUMN kurse_stand TEXT; -- JJJJ-MM-TT
