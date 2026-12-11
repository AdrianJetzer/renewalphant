# Renewalphant

Erfasst die laufenden Verträge einer einzelnen Person, kennt ihre Laufzeiten und Kündigungsfristen und erinnert rechtzeitig, bevor eine Kündigung nicht mehr möglich ist.

## Language

**Vertrag**:
Eine wiederkehrende Vereinbarung mit einem Anbieter, die durch ihr Laufzeitmodell beschrieben wird – egal ob Streaming-Dienst, Versicherung oder Fitnessstudio.
_Avoid_: Abo, Abonnement

**Subscription**:
Ein Vertrag mit dem Laufzeitmodell jederzeit kündbar. Wird aus dem Laufzeitmodell abgeleitet, ist also kein eigener Typ.
_Avoid_: Abo, Mitgliedschaft

**Laufzeitvertrag**:
Ein Vertrag mit dem Laufzeitmodell befristet oder automatische Verlängerung. Wird aus dem Laufzeitmodell abgeleitet, ist also kein eigener Typ.
_Avoid_: Vertrag (wenn nur diese Gruppe gemeint ist), Knebelvertrag

**Gruppe**:
Die Einteilung eines Vertrags in Subscription oder Laufzeitvertrag, abgeleitet aus seinem Laufzeitmodell. Die Startseite listet die beiden Gruppen getrennt.
_Avoid_: Kategorie, Typ

### Laufzeitmodelle

**Laufzeitmodell**:
Die Regel, nach der ein Vertrag läuft und endet. Jeder Vertrag hat genau eines von drei: jederzeit kündbar, befristet oder automatische Verlängerung. Die App übernimmt es so, wie der Nutzer es erfasst, und prüft es nicht rechtlich.
_Avoid_: Vertragstyp, Tarif

**Jederzeit kündbar**:
Laufzeitmodell ohne festes Ende. Der Vertrag läuft, bis der Nutzer kündigt.

**Befristet**:
Laufzeitmodell mit festem Laufzeitende, zu dem der Vertrag ohne Kündigung endet.

**Automatische Verlängerung**:
Laufzeitmodell mit Laufzeitende, Kündigungsfrist und Verlängerungsperiode. Ohne rechtzeitige Kündigung verlängert sich der Vertrag um die Verlängerungsperiode.
_Avoid_: Knebelvertrag, stillschweigende Verlängerung

**Laufzeit**:
Die Dauer der ersten Periode eines befristeten Vertrags oder eines Vertrags mit automatischer Verlängerung, in Monaten. Vertragsbeginn plus Laufzeit ergibt das erste Laufzeitende.
_Avoid_: Vertragsdauer, Mindestlaufzeit

**Verlängerungsperiode**:
Der feste Zeitraum, um den sich ein Vertrag mit automatischer Verlängerung verlängert, wenn er nicht rechtzeitig gekündigt wird.
_Avoid_: Verlängerungszeitraum, Folgelaufzeit

**Kündigungsfrist**:
Der Zeitraum in Wochen oder Monaten vor dem Laufzeitende, bis zu dem eine Kündigung eingegangen sein muss. Nur Verträge mit automatischer Verlängerung haben eine.

### Fristen

**Vertragsbeginn**:
Der Tag, an dem ein Vertrag begonnen hat. Jeder Vertrag hat einen.
_Avoid_: Startdatum, Abschlussdatum

**Laufzeitende**:
Der Tag, an dem die aktuelle Periode eines befristeten Vertrags oder eines Vertrags mit automatischer Verlängerung endet: der Vertragsbeginn plus die Laufzeit, also der Jahrestag (Beginn 13.01.2026, 12 Monate → 13.01.2027). Jederzeit kündbare Verträge haben keins.
_Avoid_: Vertragsende, Ablaufdatum

**Kündigungsstichtag**:
Der letzte Tag, an dem eine Kündigung beim Anbieter eingegangen sein muss, damit ein Vertrag mit automatischer Verlängerung zum Laufzeitende endet. Er liegt auf demselben Kalendertag wie das Laufzeitende, nur um die Kündigungsfrist früher (Laufzeitende 13.01.2027, 3 Monate → 13.10.2026). Gibt es diesen Tag im Zielmonat nicht, gilt der letzte Tag dieses Monats (31.05. minus 3 Monate → 28.02. bzw. 29.02.).
_Avoid_: Stichtag, Deadline, Kündigungsdatum

**Fortschritt**:
Wie viel Zeit bis zum nächsten Kündigungsstichtag schon vergangen ist, gezählt ab dem vorherigen Kündigungsstichtag (in der ersten Periode ab dem Vertragsbeginn). Bei befristeten Verträgen vom Vertragsbeginn bis zum Laufzeitende. Die Startseite zeigt ihn als Linie in der Vertragsfarbe.

**Frist**:
Ein Tag, bis zu dem der Nutzer handeln oder entscheiden sollte: der Kündigungsstichtag eines Vertrags mit automatischer Verlängerung oder das Laufzeitende eines befristeten Vertrags. Gekündigte Verträge und Subscriptions haben keine.
_Avoid_: Deadline, Termin

**Dringend**:
Eine Frist ist dringend, wenn sie innerhalb der längsten Vorlaufzeit ihrer Art liegt: bei einem Kündigungsstichtag der für die Kündigungserinnerung, bei einem Laufzeitende der für die Ablaufbenachrichtigung. Die Startseite hebt sie violett hervor.

**Ereignis**:
Ein Tag auf dem Zeitstrahl der Startseite. Welche ein Vertrag hat, hängt von Laufzeitmodell und Status ab: bei automatischer Verlängerung der nächste Kündigungsstichtag und das Laufzeitende, bei befristeten Verträgen das Laufzeitende, bei Subscriptions die nächste Zahlung, bei gekündigten Verträgen nur der Kündigungstermin. Es ist immer nur das jeweils nächste, damit monatlich verlängerte oder bezahlte Verträge den Zeitstrahl nicht füllen. Nicht jedes Ereignis ist eine Frist.
_Avoid_: Termin, Event

**Zeitraum**:
Wie weit der Zeitstrahl der Startseite nach vorn reicht: 1, 4 oder 12 Monate ab heute, jeweils bis zum selben Kalendertag (30.11. und 1 Monat → bis 30.12.). Gibt es diesen Tag im Zielmonat nicht, gilt der letzte Tag des Monats. Die Startseite beginnt immer mit 1 Monat. Ereignisse, die danach liegen, fallen nicht weg, sondern gelten als „später“, damit jeder Laufzeitvertrag sichtbar bleibt. Zahlungen gelten nie als später: Sie fallen weg. Statt eines Zeitraums lässt sich auch „Später“ wählen: Dann zeigt der Zeitstrahl nur die Ereignisse nach dem ersten Monat, ohne Zahlungen.
_Avoid_: Horizont, Ansicht

**Übersicht**:
Was die Startseite in einem Aufruf vom Backend bekommt: die anstehenden Fristen, die nächsten Ereignisse jedes Vertrags und die Kosten.
_Avoid_: Dashboard

**Anbieter**:
Das Unternehmen, mit dem ein Vertrag besteht und bei dem gekündigt wird. Erfasst wird er nur über seine Webseite (URL), einen eigenen Namen hat er nicht.
_Avoid_: Vertragspartner, Provider, Firma

**Kündigungsadresse**:
Die Postanschrift und/oder E-Mail-Adresse, an die eine Kündigung beim Anbieter gehen muss.

**Vertragsnummer**:
Die Nummer, unter der der Anbieter den Vertrag führt (Kundennummer, Policennummer o. Ä.). Optional; steht im Kündigungsschreiben.
_Avoid_: Kundennummer (als Feldname), Referenz

### Kosten

**Betrag**:
Was ein Vertrag pro Zahlungsintervall kostet, in seiner Währung. Ändert sich der Preis, wird er überschrieben, eine Preishistorie gibt es nicht.
_Avoid_: Preis, Gebühr, Rate

**Währung**:
Die Währung, in der ein Vertrag abgerechnet wird: CHF, EUR oder USD. Jeder Vertrag hat genau eine; sein Betrag steht immer in ihr.
_Avoid_: Devise

**Umrechnungskurs**:
Wie viel CHF eine Einheit EUR bzw. USD wert ist. Der Nutzer legt ihn selbst fest und führt ihn nach; die App holt keine Kurse. Er dient nur den Summen über mehrere Verträge, nie dem Betrag eines einzelnen Vertrags. Eine Summe, in der eine Fremdwährung umgerechnet ist, gilt als umgerechnet und stimmt nur ungefähr; die App setzt „≈“ davor. Zu den Kursen gehört ihr Stand: der Tag, an dem der Nutzer sie zuletzt geändert hat.
_Avoid_: Wechselkurs, Tageskurs

**Zahlungsintervall**:
Wie oft der Betrag fällig wird: monatlich, quartalsweise, halbjährlich, jährlich oder einmalig. Einmalig gibt es nur bei befristeten Verträgen.
_Avoid_: Abrechnungszeitraum, Turnus

**Nächste Zahlung**:
Der nächste Tag, an dem der Betrag einer Subscription fällig wird, abgeleitet aus Vertragsbeginn und Zahlungsintervall: am Vertragsbeginn und danach jedes Zahlungsintervall wieder, auf demselben Kalendertag. Gibt es diesen Tag im Monat nicht, gilt der letzte Tag des Monats. Ist heute ein solcher Tag, ist die nächste Zahlung heute.
_Avoid_: Abbuchung, Fälligkeit, Zahlungstermin

**Monatskosten**:
Der Betrag eines Vertrags, umgerechnet auf einen Monat. Bei einmaliger Zahlung wird er vom Vertragsbeginn bis zum Laufzeitende umgelegt. Beendete Verträge haben keine Monatskosten.
_Avoid_: monatliche Belastung, Fixkosten

### Kündigung und Status

**Kündigung**:
Die vom Nutzer erfasste Tatsache, dass er einen Vertrag gekündigt hat, samt Kündigungstermin. Ob die Kündigung rechtzeitig beim Anbieter eingegangen ist, prüft die App nicht.

**Kündigungsschreiben**:
Ein von der App erzeugter, versandfertiger Kündigungstext für einen Vertrag, als PDF oder als Text. Er kündigt fristgerecht zum erfassten Kündigungstermin, sonst zum Laufzeitende, hilfsweise zum nächstmöglichen Zeitpunkt; einen befristeten Vertrag zum Ende der Laufzeit, eine Subscription ohne Kündigungstermin zum nächstmöglichen Zeitpunkt. Er bittet um schriftliche Bestätigung. Für beendete Verträge gibt es keins. Der Nutzer verschickt es selbst, und die App speichert es nicht.
_Avoid_: Kündigungsbrief, Kündigungsvorlage

**Kündigungstermin**:
Der Tag, an dem ein gekündigter Vertrag endet. Bei automatischer Verlängerung ist das normalerweise das aktuelle Laufzeitende.
_Avoid_: Kündigungsdatum, Enddatum

**Status**:
Der aus den Daten abgeleitete Zustand eines Vertrags: aktiv (läuft, keine Kündigung), gekündigt (Kündigung erfasst, der Kündigungstermin ist noch nicht vorbei) oder beendet (der Kündigungstermin bzw. das Laufzeitende eines befristeten Vertrags liegt vor heute). Am Kündigungstermin selbst ist ein Vertrag also noch gekündigt.
_Avoid_: Zustand, State

**Archiv**:
Die Sammlung der beendeten Verträge. Sie bleiben dort sichtbar, zählen aber nicht mehr zu den Kosten und lösen keine Benachrichtigungen aus.
_Avoid_: Papierkorb, Historie

### Benachrichtigungen

**Kündigungserinnerung**:
Ein Hinweis an den Nutzer vor dem Kündigungsstichtag eines Vertrags mit automatischer Verlängerung, damit er noch rechtzeitig kündigen kann.
_Avoid_: Reminder, Fristwarnung

**Ablaufbenachrichtigung**:
Ein Hinweis an den Nutzer vor dem Laufzeitende eines befristeten Vertrags. Eine Frist gibt es dabei nicht. Er soll den Nutzer nur entscheiden lassen, ob er neu abschließt.
_Avoid_: Ablaufwarnung, Kündigungserinnerung (für befristete Verträge)

**Zahlungserinnerung**:
Ein Hinweis an den Nutzer am Tag vor der nächsten Zahlung einer aktiven Subscription, mit Betrag und Datum. Sie gilt für alle Subscriptions, nicht für gekündigte. Wurde der Tag davor verpasst, fällt sie weg und wird nicht nachgeholt.
_Avoid_: Zahlungshinweis, Abbuchungserinnerung

**Anlass**:
Wozu eine Benachrichtigung verschickt wird: Kündigungserinnerung, Ablaufbenachrichtigung oder Zahlungserinnerung.
_Avoid_: Typ, Grund

**Bezugsdatum**:
Der Tag, auf den sich eine Benachrichtigung bezieht: der Kündigungsstichtag bei der Kündigungserinnerung, das Laufzeitende bei der Ablaufbenachrichtigung, die nächste Zahlung bei der Zahlungserinnerung. Nach einer Verlängerung gibt es ein neues Bezugsdatum und damit neue Benachrichtigungen.

**Fällig**:
Eine Benachrichtigung ist fällig, wenn der Vertrag aktiv ist, heute zwischen Bezugsdatum minus Vorlaufzeit und dem Bezugsdatum liegt und sie noch nicht im Benachrichtigungsprotokoll steht. Was ein Ausfall verpasst hat, holt der nächste Lauf so nach. Ausnahme ist die Zahlungserinnerung: Sie ist nur genau am Tag vor der nächsten Zahlung fällig.

**Benachrichtigungsprotokoll**:
Die Liste der verschickten Benachrichtigungen, je Vertrag, Anlass, Bezugsdatum, Vorlaufzeit und Benachrichtigungskanal. Was darin steht, geht nie ein zweites Mal hinaus; was beim Versand scheiterte, steht nicht darin und wird erneut versucht.
_Avoid_: Log, Versandliste

**Benachrichtigungslauf**:
Der tägliche Durchgang, der alle fälligen Benachrichtigungen verschickt und im Benachrichtigungsprotokoll vermerkt. Er läuft beim Start des Servers, zur Versandzeit und nach dem Speichern der Einstellungen.
_Avoid_: Job, Cronjob

**Test-Benachrichtigung**:
Eine Benachrichtigung, die der Nutzer in den Einstellungen auslöst, um den Versand zu prüfen. Sie bezieht sich auf keinen Vertrag und kommt nicht ins Benachrichtigungsprotokoll.

**Benachrichtigungskanal**:
Der Weg, auf dem eine Benachrichtigung den Nutzer erreicht: E-Mail oder Push (über ntfy). Für alle Verträge gilt der Standard-Benachrichtigungskanal; pro Vertrag lässt sich die Auswahl überschreiben (nur E-Mail, nur Push oder beides). Das Benachrichtigungsprotokoll gilt pro Benachrichtigungskanal, scheitert nur einer, wird nur er erneut versucht.
_Avoid_: Kanal (ohne Zusatz), Notification-Channel

**Vorlaufzeit**:
Wie viele Tage vor dem Bezugsdatum eine Benachrichtigung verschickt wird. Es kann mehrere geben, je eine Benachrichtigung (Standard: 30 und 7 Tage vor dem Kündigungsstichtag, 30 Tage vor dem Laufzeitende). Sie gelten gleich für alle Verträge. Die Zahlungserinnerung hat keine einstellbare Vorlaufzeit: Sie kommt immer 1 Tag vorher.
_Avoid_: Vorwarnzeit, Offset

### Zugang

**Anmeldung**:
Der Nutzer gibt sein Passwort und einen Code aus seiner Authenticator-App ein und bekommt eine Session (ADR-0003).
_Avoid_: Login (im Code), Einloggen

**Code**:
Die sechsstellige Zahl aus der Authenticator-App (TOTP), die 30 Sekunden gilt und sich nur einmal verwenden lässt.
_Avoid_: Token, OTP, PIN

**TOTP-Geheimnis**:
Der Schlüssel, aus dem die Authenticator-App und die App dieselben Codes ableiten. Er wird per CLI auf dem Server eingerichtet und liegt in der Datenbank. Ein neues TOTP-Geheimnis beendet alle Sessions.
_Avoid_: Seed, Secret

**Session**:
Der angemeldete Zustand eines Browsers, getragen von einem Cookie. Sie gilt 30 Tage ab der Anmeldung oder bis zur Abmeldung.
_Avoid_: Sitzung, Login

**Sperre**:
Der gemeinsame Schutz gegen das Raten von Passwort und Code: Nach mehreren Fehlversuchen nimmt die App eine Zeit lang keine Anmeldung mehr an.
_Avoid_: Rate-Limit, Lockout

### Einstellungen

**Einstellungen**:
Die vom Nutzer änderbaren Vorgaben, die für alle Verträge gelten: Zeitzone, Versandzeit, Vorlaufzeiten, Standard-Benachrichtigungskanal, Empfänger, Absenderdaten für das Kündigungsschreiben und Umrechnungskurse. Zugangsdaten und Geheimnisse gehören nicht dazu.
_Avoid_: Settings, Konfiguration

**Zeitzone**:
Bestimmt, welcher Tag für die App „heute“ ist, und damit alle Fristen, Tage und Status. Standard ist Europe/Zurich.

**Versandzeit**:
Die Uhrzeit in der Zeitzone, zu der die App fällige Benachrichtigungen verschickt. Standard ist 08:00.

**Standard-Benachrichtigungskanal**:
Die Auswahl an Benachrichtigungskanälen, die für alle Verträge gilt, solange ein Vertrag sie nicht überschreibt. Mindestens einer, Standard ist E-Mail.
_Avoid_: Standardkanal

**Empfänger**:
Wohin Benachrichtigungen gehen: eine E-Mail-Adresse und ein ntfy-Topic für Push.

**Absenderdaten**:
Name und Anschrift des Nutzers, die als Absender im Kündigungsschreiben stehen.
