import type { Ereignis } from '@/api/client';

/** Wie weit der Zeitstrahl nach vorn reicht, in Monaten (Glossar: Zeitraum). */
export type Zeitraum = 1 | 4 | 12;

/** Was der Schalter über dem Zeitstrahl wählt: einen Zeitraum oder „Später“. Steht als `zeitraum` in der Adresse der Startseite. */
export type Wahl = Zeitraum | 'spaeter';

export const WAHLEN: Wahl[] = [1, 4, 12, 'spaeter'];

/** Die Startseite beginnt immer mit 1 Monat (Glossar: Zeitraum). */
export const STANDARD_WAHL: Wahl = 1;

/** Die Wahl aus dem Suchparameter; fehlt er oder ist er unbekannt, gilt [STANDARD_WAHL], damit alte oder kaputte Links nicht scheitern. */
export const wahlAusAdresse = (wert: unknown): Wahl => WAHLEN.find((w) => String(w) === String(wert)) ?? STANDARD_WAHL;

/** Die Suchparameter der Startseite für [wahl]: ohne Parameter bei 1 Monat, damit die Adresse kurz bleibt. */
export const startseitenSuche = (wahl: Wahl | undefined): { zeitraum?: Wahl } =>
  wahl === undefined || wahl === STANDARD_WAHL ? {} : { zeitraum: wahl };

/** Ein Ereignis mit seiner Lage auf dem massstäblichen Strahl: 0 am Anfang, 1 am Ende. */
type Platziert = Ereignis & { anteil: number };

/** Ein Monatserster im Ausschnitt, an dem sein Name steht. */
export type Monatsanfang = { iso: string; anteil: number; mitJahr: boolean };

/** „Später“ zeigt, was nach dem ersten Monat ansteht: genau das, was bei 1 Monat rechts unter „Später“ steht. */
const SPAETER_AB: Zeitraum = 1;

/**
 * Was der Zeitstrahl zeigt: der massstäbliche Strahl von [von] bis [bis] mit seinen Ereignissen und Monatsanfängen,
 * dazu die Ereignisse danach, die rechts unter „Später“ stehen. Zahlungen gelten nie als später: Sie fallen weg (Glossar: Zeitraum).
 * Bei „Später“ reicht der Strahl vom Ende des ersten Monats bis zum letzten späteren Ereignis, und rechts steht nichts mehr.
 * Nur fachliche Lage, keine Pixel; die rechnet die Komponente.
 */
export function ausschnitt(ereignisse: Ereignis[], heute: string, wahl: Wahl) {
  if (wahl === 'spaeter') {
    const von = plusMonate(heute, SPAETER_AB);
    const spaeter = nachher(ereignisse, von);
    const bis = spaeter.at(-1)?.datum ?? von;
    return { von, bis, aufStrahl: platzieren(spaeter, von, bis), spaeter: [], monate: monatsanfaenge(von, bis, true) };
  }
  const von = heute;
  const bis = plusMonate(heute, wahl);
  const aufStrahl = platzieren(ereignisse.filter((e) => e.datum <= bis), von, bis);
  return { von, bis, aufStrahl, spaeter: nachher(ereignisse, bis), monate: monatsanfaenge(von, bis, false) };
}

/** Die Ereignisse nach [grenze], ausser Zahlungen, in zeitlicher Reihenfolge. */
const nachher = (ereignisse: Ereignis[], grenze: string) =>
  ereignisse.filter((e) => e.datum > grenze && !istZahlung(e)).sort((a, b) => a.datum.localeCompare(b.datum));

function platzieren(ereignisse: Ereignis[], von: string, bis: string): Platziert[] {
  const gesamt = tageZwischen(von, bis);
  return ereignisse.map((e) => ({ ...e, anteil: gesamt === 0 ? 0 : tageZwischen(von, e.datum) / gesamt }));
}

export const istZahlung = (e: Ereignis) => e.art === 'NAECHSTE_ZAHLUNG';

/**
 * Die Monatsersten echt zwischen [von] und [bis], mit ihrer Lage auf dem Strahl. Mit [jahrBeiWechsel] tragen sie das Jahr,
 * sobald der Strahl über einen Jahreswechsel reicht (nur „Später“: dort ist nicht klar, welches Jahr gemeint ist).
 */
function monatsanfaenge(von: string, bis: string, jahrBeiWechsel: boolean): Monatsanfang[] {
  const gesamt = tageZwischen(von, bis);
  const mitJahr = jahrBeiWechsel && von.slice(0, 4) !== bis.slice(0, 4);
  const ergebnis: Monatsanfang[] = [];
  for (let erster = naechsterMonatserster(von); erster < bis; erster = naechsterMonatserster(erster)) {
    ergebnis.push({ iso: erster, anteil: tageZwischen(von, erster) / gesamt, mitJahr });
  }
  return ergebnis;
}

const naechsterMonatserster = (iso: string) => plusMonate(iso.slice(0, 8) + '01', 1);

const utc = (iso: string) => Date.UTC(Number(iso.slice(0, 4)), Number(iso.slice(5, 7)) - 1, Number(iso.slice(8, 10)));
const tageZwischen = (von: string, bis: string) => Math.round((utc(bis) - utc(von)) / 86_400_000);

/** Monate addieren. Gibt es den Tag im Zielmonat nicht, gilt der Monatsletzte (31.01. + 1 Monat = 28.02.). */
function plusMonate(iso: string, monate: number) {
  const d = new Date(utc(iso));
  const tag = d.getUTCDate();
  d.setUTCDate(1);
  d.setUTCMonth(d.getUTCMonth() + monate);
  const letzter = new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth() + 1, 0)).getUTCDate();
  d.setUTCDate(Math.min(tag, letzter));
  return d.toISOString().slice(0, 10);
}
