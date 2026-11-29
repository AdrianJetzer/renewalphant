-- Eigene Auswahl an Benachrichtigungskanälen (EMAIL, PUSH, kommagetrennt). NULL heisst: Standard aus den Einstellungen.
ALTER TABLE vertrag ADD COLUMN benachrichtigungskanaele TEXT;
