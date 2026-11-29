-- Die erfasste Kündigung. Leer, solange der Vertrag nicht gekündigt ist.
ALTER TABLE vertrag ADD COLUMN kuendigungstermin TEXT;
