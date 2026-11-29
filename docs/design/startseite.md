# Startseite: Gestaltungsentscheid

Entschieden am 29.11.2026 per Wegwerf-Prototyp. Gewonnen hat Variante **G**.
Alle Varianten liegen auf dem Branch `prototype/startseite` (`npm --prefix prototypes/startseite run dev`, dann `?variant=G`).

## Aufbau von oben nach unten

1. **Kopfkarte, schwarz** (in hellem und dunklem Thema gleich), zweispaltig, am Handy untereinander:
   - **links**: die nächste Frist als grosse Zahl („16 Tage“) mit „um *Vertrag* zu kündigen.“ bzw. „bis *Vertrag* ausläuft.“, dazu Stichtag und Folgen. Die Buttons „Kündigungsschreiben erzeugen“ und „Kündigung erfassen“ erscheinen nur, wenn die Frist innerhalb der Vorlaufzeit liegt.
   - **rechts**: „Als Nächstes“ mit den nächsten vier Fristen. Dringende haben violette Tageskacheln.
   - Steht nichts an, bleibt die Karte schwarz, aber ruhig: weisse Zahl, Label „Alles im Griff · nächste Frist“, keine Buttons.
2. **Die nächsten 12 Monate**: ein horizontaler Zeitstrahl mit weissen Kacheln, die die Initialen in der Vertragsfarbe tragen, abwechselnd über und unter der Linie. Dringende Kacheln haben einen violetten Ring, und die Monatsbeschriftungen stehen am Monatsersten.
3. **Sachlicher Teil**: Monats- und Jahreskosten mit Anzahl aktiver Verträge, ein gestapelter Kostenbalken, dann die Listen **Subscriptions** und **Verträge** (Zeilen statt Karten), zuletzt der Link zum Archiv.

## Gestaltung

- Papierhintergrund `#F6F3EE`, im dunklen Thema `#121016`. Akzentfarbe ist Violett, jeder Vertrag hat zusätzlich eine eigene Farbe.
- Schriften: Instrument Serif für Überschriften und Zahlen (Tabellenziffern), Inter für den Text.
- Schweizer Formate: `CHF 1'068.00`, `15.12.2026`, „ss“ statt „ß“.
- Bewegung zurückhaltend: Einblenden, eine gezeichnete Unterstreichung und wachsende Balken.

## Verworfen

- **Bento-Kacheln** und **Wallet-Kartenstapel mit Konfetti** (Runde 1): zu unruhig für den Listenteil.
- **Monatsraster** als Jahresübersicht (F): Der Zeitstrahl zeigt die Nähe von Fristen besser.
