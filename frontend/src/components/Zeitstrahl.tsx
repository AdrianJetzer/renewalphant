import { useEffect, useRef, useState } from 'react';
import { motion } from 'motion/react';
import type { Ereignis } from '@/api/client';
import { datum, datumKurz, EREIGNIS, betragMitWaehrung, initialen, monatKurz } from '@/lib/format';
import { cn } from '@/lib/utils';
import { vertragsfarbe } from '@/lib/vertragsfarbe';

/** Die 12 Monate sind mindestens so breit; ist weniger Platz da (Handy), lässt sich der Strahl wischen. */
const MINDESTBREITE = 640;
/** Platz rechts vom letzten Tag, damit Kachel und Beschriftung nicht abgeschnitten werden. */
const RAND = 40;
const HOEHE = 250;
/** y der Linie. */
const LINIE = 122;
/** Mindestabstand zweier Kacheln. Weil sie sich abwechseln, liegen auf derselben Seite doppelt so viele Pixel dazwischen. */
const ABSTAND = 50;
/** Die erste Kachel beginnt erst hinter „Heute“. */
const START = 56;

/**
 * Die nächsten 12 Monate als horizontaler Zeitstrahl (docs/design/startseite.md):
 * weisse Kacheln mit den Initialen in der Vertragsfarbe, abwechselnd über und unter der Linie, dringende mit violettem Ring.
 */
export function Zeitstrahl({ ereignisse, heute }: { ereignisse: Ereignis[]; heute: string }) {
  const { rahmen, achse } = useAchsenbreite();
  const gesamt = tageZwischen(heute, plusMonate(heute, 12));
  let vorige = -Infinity;
  const platziert = ereignisse.map((e) => {
    const wahr = (e.tage / gesamt) * achse;
    // Kacheln rücken nach rechts, bis sie sich nicht mehr überlappen; der Punkt auf der Linie bleibt am wahren Tag.
    const angezeigt = Math.max(wahr, START, vorige + ABSTAND);
    vorige = angezeigt;
    return { ...e, wahr, angezeigt };
  });
  const breite = Math.max(achse, vorige) + RAND;

  return (
    <div ref={rahmen} className="ohne-scrollbalken -mx-5 mt-6 overflow-x-auto px-5 sm:-mx-8 sm:px-8">
      <div className="relative" style={{ width: breite, height: HOEHE }} role="list" aria-label="Ereignisse der nächsten 12 Monate">
        <div
          aria-hidden
          className="absolute left-0 right-0 h-[2px] rounded-full bg-gradient-to-r from-violet-500 via-violet-400/40 to-stone-300/40 dark:to-white/10"
          style={{ top: LINIE - 1 }}
        />
        <span aria-hidden className="absolute size-3.5 -translate-y-1/2 rounded-full bg-primary ring-4 ring-primary/15" style={{ left: 0, top: LINIE }} />
        <span className="absolute text-[10px] font-semibold uppercase tracking-wider text-primary" style={{ left: 0, top: LINIE + 8 }}>
          Heute
        </span>
        {monatsanfaenge(heute, gesamt, achse)
          // Nahe bei „Heute“ würde die Beschriftung kollidieren.
          .filter((m) => m.x > START)
          .map((m) => (
            <span
              key={m.iso}
              aria-hidden
              className="absolute -translate-x-1/2 text-[10px] font-semibold uppercase tracking-wider text-muted-foreground"
              style={{ left: m.x, top: LINIE + 8 }}
            >
              {monatKurz(m.iso)}
            </span>
          ))}
        {platziert.length === 0 && (
          <p className="absolute text-sm text-muted-foreground" style={{ left: 0, top: LINIE + 40 }}>
            In den nächsten 12 Monaten steht nichts an.
          </p>
        )}
        {platziert.map((e) => (
          <span
            key={`punkt-${e.vertragId}-${e.art}`}
            aria-hidden
            className="absolute size-2 -translate-x-1/2 -translate-y-1/2 rounded-full"
            style={{ left: e.wahr, top: LINIE, background: vertragsfarbe(e.vertragId) }}
          />
        ))}
        {platziert.map((e, k) => {
          const oben = k % 2 === 0;
          return (
            <motion.div
              key={`${e.vertragId}-${e.art}`}
              role="listitem"
              initial={{ opacity: 0, y: oben ? -8 : 8 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ type: 'spring', stiffness: 260, damping: 24, delay: 0.2 + k * 0.07 }}
              className="absolute flex -translate-x-1/2 flex-col items-center gap-1"
              style={oben ? { left: e.angezeigt, bottom: HOEHE - LINIE + 8 } : { left: e.angezeigt, top: LINIE + 26 }}
            >
              {!oben && <Verbinder />}
              {!oben && <Kachel ereignis={e} />}
              <div className="whitespace-nowrap text-center text-[11px] leading-tight">
                {/* Bei einer Zahlung steht der Betrag statt des Datums; das Datum zeigt die Lage auf der Linie. */}
                <div className="font-semibold">{istZahlung(e) && e.betrag !== null ? betragMitWaehrung(e.betrag, e.waehrung) : datumKurz(e.datum)}</div>
                <div className="text-muted-foreground">{EREIGNIS[e.art]}</div>
              </div>
              {oben && <Kachel ereignis={e} />}
              {oben && <Verbinder />}
            </motion.div>
          );
        })}
      </div>
    </div>
  );
}

/** Fristen und Termine als weisse Kachel; die nächste Zahlung kleiner und mit gestricheltem Rand, damit sie zurücktritt. */
function Kachel({ ereignis }: { ereignis: Ereignis }) {
  const beschriftung = istZahlung(ereignis) ? `${ereignis.name}, Zahlung am ${datum(ereignis.datum)}` : ereignis.name;
  const form = istZahlung(ereignis)
    ? 'size-8 rounded-xl border border-dashed border-stone-400 text-[10px]'
    : cn(
        'size-10 rounded-2xl text-xs shadow-[0_6px_16px_-8px_rgba(0,0,0,0.3)]',
        ereignis.dringend ? 'ring-2 ring-violet-500 ring-offset-2 ring-offset-background' : 'ring-1 ring-black/5',
      );
  return (
    <span
      title={beschriftung}
      className={cn('grid place-items-center bg-white font-bold', form)}
      style={{ color: vertragsfarbe(ereignis.vertragId) }}
    >
      <span className="sr-only">{beschriftung}</span>
      <span aria-hidden>{initialen(ereignis.name)}</span>
    </span>
  );
}

const istZahlung = (e: Ereignis) => e.art === 'NAECHSTE_ZAHLUNG';

/** Die Breite der 12 Monate: so viel Platz, wie der Rahmen hat, mindestens [MINDESTBREITE]. */
function useAchsenbreite() {
  const rahmen = useRef<HTMLDivElement>(null);
  const [verfuegbar, setVerfuegbar] = useState(0);
  useEffect(() => {
    const element = rahmen.current;
    if (!element) return;
    const beobachter = new ResizeObserver(([eintrag]) => setVerfuegbar(eintrag!.contentRect.width));
    beobachter.observe(element);
    return () => beobachter.disconnect();
  }, []);
  return { rahmen, achse: Math.max(MINDESTBREITE, verfuegbar - RAND) };
}

const Verbinder = () => <span aria-hidden className="h-2 w-px bg-foreground/20" />;

/** Die Monatsersten innerhalb der nächsten 12 Monate, mit ihrer x-Position. */
function monatsanfaenge(heute: string, gesamt: number, achse: number) {
  const ergebnis: { iso: string; x: number }[] = [];
  for (let m = 1; m <= 12; m++) {
    const erster = plusMonate(heute, m).slice(0, 8) + '01';
    const tage = tageZwischen(heute, erster);
    if (tage > 0 && tage < gesamt) ergebnis.push({ iso: erster, x: (tage / gesamt) * achse });
  }
  return ergebnis;
}

// Nur fürs Layout: Die Tage bis zu jedem Ereignis liefert das Backend.
const utc = (iso: string) => Date.UTC(Number(iso.slice(0, 4)), Number(iso.slice(5, 7)) - 1, Number(iso.slice(8, 10)));
const tageZwischen = (von: string, bis: string) => Math.round((utc(bis) - utc(von)) / 86_400_000);
function plusMonate(iso: string, monate: number) {
  const d = new Date(utc(iso));
  const tag = d.getUTCDate();
  d.setUTCDate(1);
  d.setUTCMonth(d.getUTCMonth() + monate);
  const letzter = new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth() + 1, 0)).getUTCDate();
  d.setUTCDate(Math.min(tag, letzter));
  return d.toISOString().slice(0, 10);
}
