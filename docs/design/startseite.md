# Startseite: Gestaltungsentscheid

Entschieden am 29.11.2026 per Wegwerf-Prototyp. Gewonnen hat Variante **G**. Der Prototyp wurde am 04.12.2026 gelöscht. Was er entschieden hat, steht in diesem Dokument.

## Aufbau von oben nach unten

1. **Kopfkarte, schwarz** (in hellem und dunklem Thema gleich), zweispaltig, am Handy untereinander:
   - **links**: die nächste Frist als grosse Zahl („16 Tage“) mit „um *Vertrag* zu kündigen.“ bzw. „bis *Vertrag* ausläuft.“, dazu Stichtag und Folgen. Die Buttons „Kündigungsschreiben erzeugen“ und „Kündigung erfassen“ erscheinen nur, wenn die Frist innerhalb der Vorlaufzeit liegt.
   - **rechts**: „Als Nächstes“ mit den nächsten vier Fristen. Dringende haben violette Tageskacheln.
   - Steht nichts an, bleibt die Karte schwarz, aber ruhig: weisse Zahl, Label „Alles im Griff · nächste Frist“, keine Buttons.
   - Die Karte ist kompakt, etwa halb so hoch wie im Prototyp: Tageszahl 96 px (Handy 72 px), Titel 28 px (Handy 24 px), Innenabstand und Abstände rund ein Drittel kleiner. Damit die Karte wirklich halb so hoch wird, sind auch die Zeilen unter „Als Nächstes“ enger und ihre Tageskacheln kleiner (44 statt 56 px). (geändert am 30.11.2026)
2. **Der Zeitstrahl** (Überschrift je nach Wahl, anfangs „Der nächste Monat“): ein horizontaler Zeitstrahl mit weissen Kacheln, die das Datum in der Vertragsfarbe tragen (Tag gross, Monat klein darunter, geändert am 30.11.2026), abwechselnd über und unter der Linie. Dringende Kacheln haben einen violetten Ring, und die Monatsbeschriftungen stehen am Monatsersten.
   - Rechts neben der Überschrift wählt ein Segment-Schalter den Zeitraum: **1 Monat · 4 Monate · 12 Monate · Später**. Die Startseite beginnt immer mit 1 Monat. Die Wahl steht in der Adresse (`/?zeitraum=4`), damit „Zurück“ im Browser sie wiederherstellt; der Browser merkt sie sich nicht über den Besuch hinaus (geändert am 06.12.2026). Überschrift und Leertext passen sich an: „Der nächste Monat“ / „Die nächsten 4 Monate“ / „Die nächsten 12 Monate“, „Im nächsten Monat steht nichts an.“ / „In den nächsten 4 Monaten steht nichts an.“ (ergänzt am 30.11.2026)
   - Der Strahl passt sich immer der verfügbaren Breite an und scrollt nie seitlich; auf dem Handy wird er dafür durch ausweichende Reihen höher. Der Bereich „Später“ rechts nimmt höchstens 40 % der Breite; reicht das nicht, rücken seine Kacheln enger und weichen in weitere Reihen aus. Unter 640 px Fensterbreite fällt er ganz weg; die Wahl „Später“ im Schalter bleibt. (ergänzt am 06.12.2026)
   - Eine Kachel steht immer genau über bzw. unter ihrem Tag. Liegen Kacheln zu nah beieinander, weichen sie in eine weitere Reihe nach oben bzw. unten aus, nie zur Seite. Sonst rückt eine Kachel unter einen fremden Monat. (ergänzt am 30.11.2026)
   - Ein Klick auf eine Kachel samt Name und Beschriftung öffnet „Vertrag bearbeiten“ für diesen Vertrag; das gilt für alle Kacheln, auch die der nächsten Zahlung und unter „Später“. Beim Darüberfahren hebt sich die Kachel leicht ab, der Tooltip lautet „*Vertrag* bearbeiten“. Speichern, Abbrechen und „← Übersicht“ führen danach zur selben Wahl des Zeitstrahls zurück. (ergänzt am 06.12.2026)
   - Unter bzw. über jeder Kachel steht zuerst der Name des Vertrags (zu lang: gekürzt mit „…“), darunter bei einer Zahlung der Betrag, sonst die Art („kündbar bis“, „verlängert sich“, „läuft aus“). (geändert am 30.11.2026)
   - Ereignisse, die nach dem Zeitraum liegen (alle ausser Zahlungen), stehen in einem abgesetzten Bereich **„Später“** rechts nach dem letzten Monat: nicht massstäblich, in zeitlicher Reihenfolge, mit Jahr beim Monat in der Kachel. Zahlungen kommen nie dorthin. So ist jeder Laufzeitvertrag immer auf dem Strahl. (ergänzt am 30.11.2026)
   - Die Wahl **„Später“** zeigt nur diese Ereignisse, und zwar alle nach dem ersten Monat, ohne Zahlungen, auf einem eigenen, massstäblichen Strahl: vom Ende des ersten Monats bis zum letzten späteren Ereignis. Links steht statt „Heute“ das Startdatum („ab 06.01.“), die Kacheln tragen das Jahr beim Monat, und reicht der Strahl über einen Jahreswechsel, auch die Monatsnamen. Überschrift „Später“, Leertext „Nach dem nächsten Monat steht nichts an.“ Rechts gibt es dann keinen Bereich „Später“. (ergänzt am 06.12.2026)
   - Welche Ereignisse ein Vertrag hat, steht im Glossar unter *Ereignis*: Kündigungsstichtag und Laufzeitende, Laufzeitende, nächste Zahlung oder Kündigungstermin.
   - Die **nächste Zahlung** einer Subscription hat eine eigene, ruhigere Kachel: kleiner, gestrichelter Rand, Datum in der Vertragsfarbe, darunter Name und Betrag. Sie ist nie dringend.
   - Das Laufzeitende eines Vertrags mit automatischer Verlängerung hat die normale Kachel ohne Ring, darunter „verlängert sich“.
   - Der Strahl ist immer da. Steht nichts an, zeigt er „Heute“, die Monate und „In den nächsten *n* Monaten steht nichts an.“ (ergänzt am 29.11.2026)
3. **Sachlicher Teil**: Monats- und Jahreskosten mit Anzahl aktiver Verträge, ein gestapelter Kostenbalken, dann die Listen **Subscriptions** und **Verträge** (Zeilen statt Karten), zuletzt der Link zum Archiv. „Vertrag erfassen“ steht nicht hier, sondern oben in der Kopfleiste (siehe unten).
   - Eine Zeile zeigt links Monogramm, Name und darunter die URL des Anbieters (gekürzt mit „…“, wenn sie zu lang ist) · Kurzinfo; auf dem Handy stehen URL und Kurzinfo untereinander, und die Kurzinfo darf umbrechen. Die Zeile selbst ist nicht klickbar.
   - Rechts, vor dem Betrag, stehen zwei Icons, immer sichtbar, mit Tooltip: **Webseite** öffnet die URL in einem neuen Tab („Webseite von *Vertrag* öffnen“), **Bearbeiten** führt zum Vertrag („*Vertrag* bearbeiten“). Ist der Anbieter noch keine gültige URL (alte Daten), fehlt das Webseiten-Icon.
   - Das Archiv hat dieselben Zeilen, nur ohne Betrag. (ergänzt am 30.11.2026)

## Kopfleiste

Links „Renewalphant.“ als Link, der immer zur Startseite mit 1 Monat führt (ergänzt am 06.12.2026), rechts Datum (nur wenn die Kopfleiste breit genug ist), ein violetter Button **„+ Vertrag erfassen“**, „Einstellungen“ und „Abmelden“. Auf dem Handy ist der Button nur ein rundes „+“ mit Tooltip, weil „+ Vertrag“ die Kopfleiste über 375 px hinaus verbreitert; dort sind auch Logo (22 px) und Text (13 px) etwas kleiner. Die leere Startseite behält ihren grossen Button „Ersten Vertrag erfassen“. (ergänzt am 30.11.2026)

## Gestaltung

- Papierhintergrund `#F6F3EE`, im dunklen Thema `#121016`. Akzentfarbe ist Violett, jeder Vertrag hat zusätzlich eine eigene Farbe.
- Schriften: Instrument Serif für Überschriften und Zahlen (Tabellenziffern), Inter für den Text.
- Schweizer Formate: `CHF 1'068.00`, `EUR 15.90`, `15.12.2026`, „ss“ statt „ß“. Summen über mehrere Währungen sind in CHF umgerechnet und mit „≈“ markiert.
- Bewegung zurückhaltend: Einblenden, eine gezeichnete Unterstreichung und wachsende Balken.

## Verworfen

- **Bento-Kacheln** und **Wallet-Kartenstapel mit Konfetti** (Runde 1): zu unruhig für den Listenteil.
- **Monatsraster** als Jahresübersicht (F): Der Zeitstrahl zeigt die Nähe von Fristen besser.
