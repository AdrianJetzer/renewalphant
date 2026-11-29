import type { Vertrag } from '@/api/client';

/** Summe der Monatskosten. Beendete Verträge haben keine, gekündigte zählen bis zum Kündigungstermin. */
export const summeMonatskosten = (vertraege: Vertrag[]) => vertraege.reduce((summe, v) => summe + v.monatskosten, 0);

/** Kosten über alle Verträge, die noch Kosten verursachen (nicht beendet). */
export function kosten(vertraege: Vertrag[]) {
  const mitKosten = vertraege.filter((v) => v.status !== 'BEENDET');
  const monat = summeMonatskosten(mitKosten);
  return {
    monat,
    jahr: monat * 12,
    anzahlAktiv: vertraege.filter((v) => v.status === 'AKTIV').length,
    mitKosten,
  };
}
