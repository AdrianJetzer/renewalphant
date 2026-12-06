import { describe, expect, it } from 'vitest';
import type { Ereignis } from '@/api/client';
import { ausschnitt, wahlAusAdresse } from '@/lib/ausschnitt';

const ereignis = (datum: string, art: Ereignis['art'] = 'KUENDIGUNGSSTICHTAG', name = datum): Ereignis => ({
  vertragId: name,
  name,
  art,
  datum,
  tage: 0,
  dringend: false,
  betrag: null,
  waehrung: 'CHF',
});

const daten = (liste: { datum: string }[]) => liste.map((e) => e.datum);

describe('Ausschnitt für einen Zeitraum', () => {
  it('legt Ereignisse im Zeitraum auf den Strahl und spätere unter „später“, ohne Zahlungen', () => {
    const a = ausschnitt(
      [
        ereignis('2026-12-20'),
        ereignis('2026-12-24', 'NAECHSTE_ZAHLUNG'),
        ereignis('2027-01-10', 'NAECHSTE_ZAHLUNG'),
        ereignis('2027-03-13', 'LAUFZEITENDE'),
      ],
      '2026-12-06',
      1,
    );
    expect(daten(a.aufStrahl)).toEqual(['2026-12-20', '2026-12-24']);
    expect(daten(a.spaeter)).toEqual(['2027-03-13']);
  });

  it.each([
    { heute: '2027-01-31', zeitraum: 1 as const, bis: '2027-02-28' },
    { heute: '2028-01-31', zeitraum: 1 as const, bis: '2028-02-29' },
    { heute: '2026-11-30', zeitraum: 1 as const, bis: '2026-12-30' },
    { heute: '2026-12-06', zeitraum: 4 as const, bis: '2027-04-06' },
    { heute: '2026-12-06', zeitraum: 12 as const, bis: '2027-12-06' },
  ])('$heute plus $zeitraum Monat(e) endet am $bis', ({ heute, zeitraum, bis }) => {
    expect(ausschnitt([], heute, zeitraum).bis).toBe(bis);
  });

  it('legt ein Ereignis genau am Ende auf den Strahl, ans rechte Ende', () => {
    const a = ausschnitt([ereignis('2027-02-28'), ereignis('2027-03-01')], '2027-01-31', 1);
    expect(a.aufStrahl).toEqual([expect.objectContaining({ datum: '2027-02-28', anteil: 1 })]);
    expect(daten(a.spaeter)).toEqual(['2027-03-01']);
  });

  it('setzt ein Ereignis heute an den Anfang und eines in der Mitte in die Mitte', () => {
    const a = ausschnitt([ereignis('2027-04-01'), ereignis('2027-04-16')], '2027-04-01', 1);
    expect(a.aufStrahl.map((e) => e.anteil)).toEqual([0, 0.5]);
  });

  it('nennt die Monatsersten zwischen Anfang und Ende', () => {
    expect(ausschnitt([], '2026-12-06', 4).monate).toEqual([
      { iso: '2027-01-01', anteil: 26 / 121, mitJahr: false },
      { iso: '2027-02-01', anteil: 57 / 121, mitJahr: false },
      { iso: '2027-03-01', anteil: 85 / 121, mitJahr: false },
      { iso: '2027-04-01', anteil: 116 / 121, mitJahr: false },
    ]);
  });

  it('nennt keinen Monatsersten, der auf den Anfang fällt', () => {
    expect(ausschnitt([], '2027-03-01', 1).monate).toEqual([]);
  });
});

describe('Wahl aus der Adresse', () => {
  it.each([
    { wert: 1, wahl: 1 },
    { wert: 4, wahl: 4 },
    { wert: 12, wahl: 12 },
    { wert: '4', wahl: 4 },
    { wert: undefined, wahl: 1 },
    { wert: 7, wahl: 1 },
    { wert: 'spaeter', wahl: 'spaeter' },
    { wert: 'irgendwas', wahl: 1 },
    { wert: null, wahl: 1 },
  ])('$wert ergibt $wahl', ({ wert, wahl }) => {
    expect(wahlAusAdresse(wert)).toBe(wahl);
  });
});

describe('Ausschnitt „Später“', () => {
  const ereignisse = [
    ereignis('2027-01-06'),
    ereignis('2027-01-07', 'LAUFZEITENDE_MIT_VERLAENGERUNG'),
    ereignis('2027-02-10', 'NAECHSTE_ZAHLUNG'),
    ereignis('2027-03-31', 'KUENDIGUNGSTERMIN'),
    ereignis('2027-12-15', 'LAUFZEITENDE'),
  ];

  it('zeigt massstäblich nur Ereignisse nach dem ersten Monat, ohne Zahlungen, bis zum letzten', () => {
    const a = ausschnitt(ereignisse, '2026-12-06', 'spaeter');
    expect(a.von).toBe('2027-01-06');
    expect(a.bis).toBe('2027-12-15');
    expect(daten(a.aufStrahl)).toEqual(['2027-01-07', '2027-03-31', '2027-12-15']);
    expect(a.aufStrahl.at(-1)?.anteil).toBe(1);
    expect(a.spaeter).toEqual([]);
  });

  it('ist leer, wenn nach dem ersten Monat nichts ansteht', () => {
    const a = ausschnitt([ereignis('2026-12-20'), ereignis('2027-02-10', 'NAECHSTE_ZAHLUNG')], '2026-12-06', 'spaeter');
    expect(a.aufStrahl).toEqual([]);
    expect(a.spaeter).toEqual([]);
    expect(a.monate).toEqual([]);
  });

  it('versieht die Monatsersten mit dem Jahr, wenn der Strahl über einen Jahreswechsel reicht', () => {
    const a = ausschnitt([ereignis('2027-03-10')], '2026-11-20', 'spaeter');
    expect(a.monate.map((m) => [m.iso, m.mitJahr])).toEqual([
      ['2027-01-01', true],
      ['2027-02-01', true],
      ['2027-03-01', true],
    ]);
  });

  it('lässt das Jahr weg, wenn der Strahl im selben Jahr bleibt', () => {
    const a = ausschnitt([ereignis('2027-05-10')], '2027-01-15', 'spaeter');
    expect(a.monate.every((m) => !m.mitJahr)).toBe(true);
  });
});
