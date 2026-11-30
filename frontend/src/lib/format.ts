import type { Ereignis, Vertrag, Waehrung, Zahlungsintervall } from '@/api/client';

/** Bis die Einstellungen geladen sind. */
export const STANDARD_ZEITZONE = 'Europe/Zurich';

const chfFormat = new Intl.NumberFormat('de-CH', { style: 'currency', currency: 'CHF' });
const chfRundFormat = new Intl.NumberFormat('de-CH', { style: 'currency', currency: 'CHF', maximumFractionDigits: 0 });

/** „CHF 1'068.00“ */
export const chf = (betrag: number) => chfFormat.format(betrag);
/** „CHF 1'068“ */
export const chfRund = (betrag: number) => chfRundFormat.format(betrag);

/** Die Währungen, in denen ein Vertrag abgerechnet werden kann; CHF zuerst, weil neue Verträge damit beginnen. */
export const WAEHRUNGEN: Waehrung[] = ['CHF', 'EUR', 'USD'];

/** Immer mit dem Währungscode („USD 15.90“, nicht „$ 15.90“), im Schweizer Format. */
const formateJeWaehrung = Object.fromEntries(
  WAEHRUNGEN.map((w) => [w, new Intl.NumberFormat('de-CH', { style: 'currency', currency: w, currencyDisplay: 'code' })]),
) as Record<Waehrung, Intl.NumberFormat>;
/** Ein Betrag in der Währung seines Vertrags: „EUR 15.90“. */
export const betragMitWaehrung = (betrag: number, waehrung: Waehrung) => formateJeWaehrung[waehrung].format(betrag);

/** Eine Summe in CHF; „≈“ davor, wenn Fremdwährungen darin umgerechnet sind. */
export const summe = (betrag: number, umgerechnet: boolean, format: (b: number) => string = chf) =>
  `${umgerechnet ? '≈ ' : ''}${format(betrag)}`;

/** „15.12.2026“ */
export const datum = (iso: string) => {
  const [jahr, monat, tag] = iso.split('-');
  return `${tag}.${monat}.${jahr}`;
};

/** „Sonntag, 29. November“ */
export const wochentagLang = (d: Date, zeitzone = STANDARD_ZEITZONE) =>
  new Intl.DateTimeFormat('de-CH', { weekday: 'long', day: 'numeric', month: 'long', timeZone: zeitzone }).format(d);

/** Heute als ISO-Datum in der Zeitzone aus den Einstellungen, z. B. für Formular-Vorgaben. */
export const heuteIso = (zeitzone = STANDARD_ZEITZONE) => new Intl.DateTimeFormat('en-CA', { timeZone: zeitzone }).format(new Date());

/** Der Tag im Monat ohne führende Null: „2026-12-05“ → 5. */
export const tagImMonat = (iso: string) => Number(iso.slice(8, 10));

/** Das Jahr zweistellig: „2028-08-01“ → „28“. */
export const jahrKurz = (iso: string) => iso.slice(2, 4);

const MONATE = ['Jan', 'Feb', 'Mär', 'Apr', 'Mai', 'Jun', 'Jul', 'Aug', 'Sep', 'Okt', 'Nov', 'Dez'];
/** „Okt“ */
export const monatKurz = (iso: string) => MONATE[Number(iso.slice(5, 7)) - 1]!;

/** „1 Tag“, „16 Tage“ – nur das Wort. */
export const tageWort = (tage: number) => (tage === 1 ? 'Tag' : 'Tage');

/** Was an einem Ereignis passiert, vor dem Datum zu lesen: „kündbar bis 13.10.2026“. */
export const EREIGNIS: Record<Ereignis['art'], string> = {
  KUENDIGUNGSSTICHTAG: 'kündbar bis',
  LAUFZEITENDE: 'läuft aus',
  LAUFZEITENDE_MIT_VERLAENGERUNG: 'verlängert sich',
  NAECHSTE_ZAHLUNG: 'Zahlung',
  KUENDIGUNGSTERMIN: 'endet',
};

export const ZAHLUNGSINTERVALL: Record<Zahlungsintervall, string> = {
  MONATLICH: 'monatlich',
  QUARTALSWEISE: 'quartalsweise',
  HALBJAEHRLICH: 'halbjährlich',
  JAEHRLICH: 'jährlich',
  EINMALIG: 'einmalig',
};

/** Kurzinfo unter dem Namen, z. B. „jederzeit kündbar · monatlich“ oder „kündbar bis 15.12.2026“. */
export function kurzinfo(v: Vertrag): string {
  const ende = endetAm(v);
  if (v.status === 'BEENDET') return ende ? `beendet am ${datum(ende)}` : 'beendet';
  if (v.status === 'GEKUENDIGT' && ende) return `gekündigt · endet ${datum(ende)}`;
  switch (v.laufzeitmodell.art) {
    case 'JEDERZEIT_KUENDBAR':
      return `jederzeit kündbar · ${ZAHLUNGSINTERVALL[v.zahlungsintervall]}`;
    case 'BEFRISTET':
      return `läuft aus am ${datum(v.laufzeitende!)}`;
    case 'AUTOMATISCHE_VERLAENGERUNG':
      return `kündbar bis ${datum(v.kuendigungsstichtag!)}`;
  }
}

/** Der Tag, an dem der Vertrag endet bzw. geendet hat, so wie ihn das Backend liefert: Kündigungstermin, sonst Laufzeitende. */
const endetAm = (v: Vertrag) => v.kuendigung?.kuendigungstermin ?? v.laufzeitende ?? undefined;

export const initialen = (name: string) =>
  name
    .split(/\s+/)
    .filter((wort) => /^\p{L}/u.test(wort))
    .map((wort) => wort[0])
    .slice(0, 2)
    .join('')
    .toUpperCase();
