-- Vertragsnummer und Kündigungsadresse für das Kündigungsschreiben. Alle optional.
ALTER TABLE vertrag ADD COLUMN vertragsnummer TEXT;
ALTER TABLE vertrag ADD COLUMN kuendigungsadresse_post TEXT;
ALTER TABLE vertrag ADD COLUMN kuendigungsadresse_email TEXT;
