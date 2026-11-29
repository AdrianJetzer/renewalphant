-- Angaben der Laufzeitmodelle befristet und automatische Verlängerung. Leer bei jederzeit kündbar.
ALTER TABLE vertrag ADD COLUMN laufzeit_monate INTEGER;
ALTER TABLE vertrag ADD COLUMN kuendigungsfrist_menge INTEGER;
ALTER TABLE vertrag ADD COLUMN kuendigungsfrist_einheit TEXT;
ALTER TABLE vertrag ADD COLUMN verlaengerungsperiode_monate INTEGER;
