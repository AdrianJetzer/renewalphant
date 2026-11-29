import type { Vertrag, Zahlungsintervall } from '@/api/client';

const ZEITZONE = 'Europe/Zurich';

const chfFormat = new Intl.NumberFormat('de-CH', { style: 'currency', currency: 'CHF' });
const chfRundFormat = new Intl.NumberFormat('de-CH', { style: 'currency', currency: 'CHF', maximumFractionDigits: 0 });

/** „CHF 1'068.00“ */
export const chf = (betrag: number) => chfFormat.format(betrag);
/** „CHF 1'068“ */
export const chfRund = (betrag: number) => chfRundFormat.format(betrag);

/** „Sonntag, 29. November“ */
export const wochentagLang = (d: Date) =>
  new Intl.DateTimeFormat('de-CH', { weekday: 'long', day: 'numeric', month: 'long', timeZone: ZEITZONE }).format(d);

/** Heute als ISO-Datum in der Zeitzone der App, z. B. für Formular-Vorgaben. */
export const heuteIso = () => new Intl.DateTimeFormat('en-CA', { timeZone: ZEITZONE }).format(new Date());

export const ZAHLUNGSINTERVALL: Record<Zahlungsintervall, string> = {
  MONATLICH: 'monatlich',
  QUARTALSWEISE: 'quartalsweise',
  HALBJAEHRLICH: 'halbjährlich',
  JAEHRLICH: 'jährlich',
  EINMALIG: 'einmalig',
};

/** Kurzinfo unter dem Namen, z. B. „jederzeit kündbar · monatlich“. */
export function kurzinfo(v: Vertrag): string {
  switch (v.laufzeitmodell.art) {
    case 'JEDERZEIT_KUENDBAR':
      return `jederzeit kündbar · ${ZAHLUNGSINTERVALL[v.zahlungsintervall]}`;
  }
}

export const initialen = (name: string) =>
  name
    .split(/\s+/)
    .filter((wort) => /^\p{L}/u.test(wort))
    .map((wort) => wort[0])
    .slice(0, 2)
    .join('')
    .toUpperCase();
