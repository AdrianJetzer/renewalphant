import { useEffect, useRef, useState } from 'react';
import { motion } from 'motion/react';
import type { Ereignis } from '@/api/client';
import { datum, EREIGNIS, betragMitWaehrung, jahrKurz, monatKurz, tagImMonat } from '@/lib/format';
import { cn } from '@/lib/utils';
import { vertragsfarbe } from '@/lib/vertragsfarbe';

/** Wie weit der Strahl nach vorn reicht, in Monaten (Glossar: Zeitraum). */
type Zeitraum = 1 | 4 | 12;
/** Die Texte je Zeitraum, in der Reihenfolge des Schalters. */
const TEXTE: Record<Zeitraum, { schalter: string; titel: string; ereignisse: string; leer: string }> = {
  1: { schalter: '1 Monat', titel: 'Der nächste Monat', ereignisse: 'Ereignisse des nächsten Monats', leer: 'Im nächsten Monat steht nichts an.' },
  4: { schalter: '4 Monate', titel: 'Die nächsten 4 Monate', ereignisse: 'Ereignisse der nächsten 4 Monate', leer: 'In den nächsten 4 Monaten steht nichts an.' },
  12: { schalter: '12 Monate', titel: 'Die nächsten 12 Monate', ereignisse: 'Ereignisse der nächsten 12 Monate', leer: 'In den nächsten 12 Monaten steht nichts an.' },
};
const ZEITRAEUME: Zeitraum[] = [1, 4, 12];
const STANDARD: Zeitraum = 4;
const SPEICHER = 'zeitstrahl.zeitraum';

/** Die Achse ist mindestens so breit; ist weniger Platz da (Handy), lässt sich der Strahl wischen. */
const MINDESTBREITE = 640;
/** Platz links von „Heute“, damit eine Kachel am ersten Tag nicht über den Rand ragt. */
const LINKS = 36;
/** Platz rechts vom letzten Tag, damit Kachel und Beschriftung nicht abgeschnitten werden. */
const RAND = 40;
/** Zwei Kacheln derselben Reihe liegen mindestens so weit auseinander, sonst überlappen ihre Beschriftungen. */
const KACHELABSTAND = 84;
/** Abstand zweier Reihen auf derselben Seite der Linie. */
const REIHE = 84;
/** Platz über der Linie für die innerste Reihe; jede weitere Reihe kommt dazu. */
const OBEN = 122;
/** Platz unter der Linie für Monate und die innerste Reihe; jede weitere Reihe kommt dazu. */
const UNTEN = 128;
/** Länge des Verbinders in der innersten Reihe. */
const VERBINDER = 8;
/** So weit rechts von „Heute“ beginnt frühestens eine Monatsbeschriftung, sonst überlappen die beiden. */
const NACH_HEUTE = 40;
/** Zwei Monatsbeschriftungen liegen mindestens so weit auseinander. */
const MONATSABSTAND = 34;
/** Lücke zwischen dem Ende des Zeitraums und der ersten Kachel unter „Später“. */
const SPAETER_LUECKE = 64;
/** Abstand zweier Kacheln unter „Später“: halb so weit wie in einer Reihe, sie wechseln also die Seite. */
const SPAETER_SCHRITT = KACHELABSTAND / 2;
/** So weit nach dem Ende des Zeitraums beginnen die gestrichelte Linie und die Beschriftung „Später“. */
const SPAETER_LINIE = 16;

/**
 * Der Zeitstrahl der Startseite mit Überschrift und Schalter für den Zeitraum (docs/design/startseite.md):
 * weisse Kacheln mit dem Datum in der Vertragsfarbe, darunter Name und Betrag bzw. Art, immer genau über bzw. unter ihrem Tag;
 * zu nahe Kacheln weichen in eine äussere Reihe aus.
 */
export function Zeitstrahl({ ereignisse, heute }: { ereignisse: Ereignis[]; heute: string }) {
  const [zeitraum, setZeitraum] = useGemerkterZeitraum();
  return (
    <section className="mt-16">
      <div className="flex flex-wrap items-end justify-between gap-x-6 gap-y-4">
        <h2 className="font-serif text-[34px] leading-none">{TEXTE[zeitraum].titel}</h2>
        <Schalter wert={zeitraum} aendern={setZeitraum} />
      </div>
      <Strahl ereignisse={ereignisse} heute={heute} zeitraum={zeitraum} />
    </section>
  );
}

function Schalter({ wert, aendern }: { wert: Zeitraum; aendern: (z: Zeitraum) => void }) {
  return (
    <fieldset className="flex rounded-full bg-muted p-1 text-xs font-medium">
      <legend className="sr-only">Zeitraum</legend>
      {ZEITRAEUME.map((z) => (
        <label key={z} className="cursor-pointer">
          <input type="radio" name="zeitraum" className="peer sr-only" checked={wert === z} onChange={() => aendern(z)} />
          <span
            className={cn(
              'block rounded-full px-3 py-1.5 text-muted-foreground transition-colors hover:text-foreground',
              'peer-checked:bg-background peer-checked:text-foreground peer-checked:shadow-sm',
              'peer-focus-visible:ring-2 peer-focus-visible:ring-ring',
            )}
          >
            {TEXTE[z].schalter}
          </span>
        </label>
      ))}
    </fieldset>
  );
}

function Strahl({ ereignisse, heute, zeitraum }: { ereignisse: Ereignis[]; heute: string; zeitraum: Zeitraum }) {
  const ende = plusMonate(heute, zeitraum);
  const gesamt = tageZwischen(heute, ende);
  // Nach dem Zeitraum zählt alles ausser Zahlungen; die kommen nie unter „Später“ (Glossar: Zeitraum).
  const spaeter = ereignisse.filter((e) => e.datum > ende && !istZahlung(e));
  const spaeterBreite = spaeter.length === 0 ? 0 : SPAETER_LUECKE + (spaeter.length - 1) * SPAETER_SCHRITT;
  const { rahmen, achse } = useAchsenbreite(spaeterBreite);
  const spaeterAb = LINKS + achse + SPAETER_LUECKE;
  const platziert = inReihen([
    ...ereignisse.filter((e) => e.datum <= ende).map((e) => ({ ...e, x: LINKS + (e.tage / gesamt) * achse, imZeitraum: true })),
    ...spaeter.map((e, i) => ({ ...e, x: spaeterAb + i * SPAETER_SCHRITT, imZeitraum: false })),
  ]);
  const reihenOben = Math.max(1, ...platziert.filter((e) => e.oben).map((e) => e.reihe + 1));
  const reihenUnten = Math.max(1, ...platziert.filter((e) => !e.oben).map((e) => e.reihe + 1));
  const linie = OBEN + (reihenOben - 1) * REIHE;
  const hoehe = linie + UNTEN + (reihenUnten - 1) * REIHE;
  const breite = LINKS + achse + spaeterBreite + RAND;

  return (
    <div ref={rahmen} className="ohne-scrollbalken -mx-5 mt-6 overflow-x-auto px-5 sm:-mx-8 sm:px-8">
      <div className="relative" style={{ width: breite, height: hoehe }} role="list" aria-label={spaeter.length > 0 ? `${TEXTE[zeitraum].ereignisse} und Späteres` : TEXTE[zeitraum].ereignisse}>
        <div
          aria-hidden
          className="absolute h-[2px] rounded-full bg-gradient-to-r from-violet-500 via-violet-400/40 to-stone-300/40 dark:to-white/10"
          style={{ left: LINKS, width: achse + (spaeter.length > 0 ? 0 : RAND), top: linie - 1 }}
        />
        {spaeter.length > 0 && (
          <>
            {/* „Später“ ist nicht massstäblich: abgesetzt durch eine Lücke und eine gestrichelte Linie. */}
            <div
              aria-hidden
              className="absolute border-t-2 border-dashed border-stone-300/60 dark:border-white/15"
              style={{ left: LINKS + achse + SPAETER_LINIE, right: 0, top: linie - 1 }}
            />
            <span
              className="absolute text-[10px] font-semibold uppercase tracking-wider text-muted-foreground"
              style={{ left: LINKS + achse + SPAETER_LINIE, top: linie + 8 }}
            >
              Später
            </span>
          </>
        )}
        <span aria-hidden className="absolute size-3.5 -translate-x-1/2 -translate-y-1/2 rounded-full bg-primary ring-4 ring-primary/15" style={{ left: LINKS, top: linie }} />
        <span className="absolute -translate-x-1/2 text-[10px] font-semibold uppercase tracking-wider text-primary" style={{ left: LINKS, top: linie + 8 }}>
          Heute
        </span>
        {monatsbeschriftungen(monatsanfaenge(heute, zeitraum, gesamt, achse)).map((m) => (
            <span
              key={m.iso}
              aria-hidden
              className="absolute -translate-x-1/2 text-[10px] font-semibold uppercase tracking-wider text-muted-foreground"
              style={{ left: LINKS + m.x, top: linie + 8 }}
            >
              {monatKurz(m.iso)}
            </span>
          ))}
        {/* Leer nur, wenn auch unter „Später“ nichts steht. */}
        {platziert.length === 0 && (
          <p className="absolute text-sm text-muted-foreground" style={{ left: 0, top: linie + 40 }}>
            {TEXTE[zeitraum].leer}
          </p>
        )}
        {platziert.map((e) => (
          <span
            key={`punkt-${e.vertragId}-${e.art}`}
            aria-hidden
            className="absolute size-2 -translate-x-1/2 -translate-y-1/2 rounded-full"
            style={{ left: e.x, top: linie, background: vertragsfarbe(e.vertragId) }}
          />
        ))}
        {platziert.map((e, k) => {
          const verbinder = <Verbinder laenge={VERBINDER + e.reihe * REIHE} />;
          return (
            <motion.div
              // Mit dem Zeitraum im Schlüssel blenden die Kacheln nach einem Wechsel neu ein; der Strahl selbst bleibt und behält seine Breite.
              key={`${zeitraum}-${e.vertragId}-${e.art}`}
              role="listitem"
              initial={{ opacity: 0, y: e.oben ? -8 : 8 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ type: 'spring', stiffness: 260, damping: 24, delay: 0.2 + k * 0.07 }}
              className="absolute flex -translate-x-1/2 flex-col items-center gap-1"
              // Innere Reihen liegen über den Verbindern äusserer Reihen, die an ihnen vorbei zur Linie laufen.
              style={{ ...(e.oben ? { bottom: hoehe - linie + 8 } : { top: linie + 26 }), left: e.x, zIndex: 100 - e.reihe }}
            >
              {!e.oben && verbinder}
              {!e.oben && <Kachel ereignis={e} mitJahr={!e.imZeitraum} />}
              <Beschriftung ereignis={e} />
              {e.oben && <Kachel ereignis={e} mitJahr={!e.imZeitraum} />}
              {e.oben && verbinder}
            </motion.div>
          );
        })}
      </div>
    </div>
  );
}

/**
 * Verteilt die Kacheln auf Reihen über und unter der Linie, ohne sie zu verschieben: Jede bekommt die innerste Reihe,
 * in der die vorige Kachel mindestens [KACHELABSTAND] entfernt ist. Bei Gleichstand wechselt die Seite, damit der Strahl ruhig bleibt.
 */
function inReihen<T extends { x: number }>(ereignisse: T[]) {
  const letzte = { oben: [] as number[], unten: [] as number[] };
  const freieReihe = (reihen: number[], x: number) => {
    const r = reihen.findIndex((vorige) => x - vorige >= KACHELABSTAND);
    return r === -1 ? reihen.length : r;
  };
  let vorigeOben = false;
  return [...ereignisse]
    .sort((a, b) => a.x - b.x)
    .map((e) => {
      const r = { oben: freieReihe(letzte.oben, e.x), unten: freieReihe(letzte.unten, e.x) };
      const oben = r.oben === r.unten ? !vorigeOben : r.oben < r.unten;
      const reihe = oben ? r.oben : r.unten;
      (oben ? letzte.oben : letzte.unten)[reihe] = e.x;
      vorigeOben = oben;
      return { ...e, oben, reihe };
    });
}

/**
 * Fristen und Termine als weisse Kachel mit dem Datum; die nächste Zahlung kleiner und mit gestricheltem Rand, damit sie zurücktritt.
 * Unter „Später“ steht das Jahr beim Monat ([mitJahr]), weil die Lage auf der Linie dort nichts über das Datum sagt.
 */
function Kachel({ ereignis, mitJahr }: { ereignis: Ereignis; mitJahr: boolean }) {
  const form = istZahlung(ereignis)
    ? 'size-10 rounded-xl border border-dashed border-stone-400'
    : cn(
        'size-12 rounded-2xl shadow-[0_6px_16px_-8px_rgba(0,0,0,0.3)]',
        ereignis.dringend ? 'ring-2 ring-violet-500 ring-offset-2 ring-offset-background' : 'ring-1 ring-black/5',
      );
  return (
    <span
      title={`${ereignis.name}: ${zweiteZeile(ereignis)} am ${datum(ereignis.datum)}`}
      className={cn('grid place-content-center bg-white text-center leading-none', form)}
      style={{ color: vertragsfarbe(ereignis.vertragId) }}
    >
      <span className="sr-only">am {datum(ereignis.datum)}</span>
      <span aria-hidden className={cn('tabular font-bold', istZahlung(ereignis) ? 'text-[13px]' : 'text-base')}>
        {tagImMonat(ereignis.datum)}
      </span>
      <span aria-hidden className="mt-0.5 text-[9px] font-semibold uppercase tracking-wider">
        {monatKurz(ereignis.datum)}
        {mitJahr && ` ${jahrKurz(ereignis.datum)}`}
      </span>
    </span>
  );
}

/** Unter bzw. über der Kachel: der Name des Vertrags, darunter der Betrag einer Zahlung oder die Art des Ereignisses. */
function Beschriftung({ ereignis }: { ereignis: Ereignis }) {
  return (
    <div className="rounded bg-background px-1 text-center text-[11px] leading-tight" style={{ maxWidth: KACHELABSTAND - 4 }}>
      <div className="truncate font-semibold">{ereignis.name}</div>
      <div className="truncate text-muted-foreground">{zweiteZeile(ereignis)}</div>
    </div>
  );
}

/** Bei einer Zahlung der Betrag, sonst die Art („kündbar bis“, „verlängert sich“ …). */
const zweiteZeile = (e: Ereignis) => (istZahlung(e) ? (e.betrag === null ? '' : betragMitWaehrung(e.betrag, e.waehrung)) : EREIGNIS[e.art]);

const istZahlung = (e: Ereignis) => e.art === 'NAECHSTE_ZAHLUNG';

/** Die Breite der Achse: so viel Platz, wie der Rahmen nach [reserviert] (für „Später“) noch hat, mindestens [MINDESTBREITE]. */
function useAchsenbreite(reserviert: number) {
  const rahmen = useRef<HTMLDivElement>(null);
  const [verfuegbar, setVerfuegbar] = useState(0);
  useEffect(() => {
    const element = rahmen.current;
    if (!element) return;
    const beobachter = new ResizeObserver(([eintrag]) => setVerfuegbar(eintrag!.contentRect.width));
    beobachter.observe(element);
    return () => beobachter.disconnect();
  }, []);
  return { rahmen, achse: Math.max(MINDESTBREITE, verfuegbar - LINKS - RAND - reserviert) };
}

/** Der zuletzt gewählte Zeitraum aus dem Browser; fehlt er, ist er ungültig oder ist der Speicher gesperrt, gelten [STANDARD] Monate. */
function useGemerkterZeitraum() {
  const [zeitraum, setZeitraum] = useState<Zeitraum>(() => {
    try {
      const gespeichert = Number(localStorage.getItem(SPEICHER));
      return ZEITRAEUME.find((z) => z === gespeichert) ?? STANDARD;
    } catch {
      return STANDARD;
    }
  });
  const aendern = (z: Zeitraum) => {
    setZeitraum(z);
    try {
      localStorage.setItem(SPEICHER, String(z));
    } catch {
      // Ohne Speicher gilt die Wahl, solange die Seite offen ist.
    }
  };
  return [zeitraum, aendern] as const;
}

const Verbinder = ({ laenge }: { laenge: number }) => <span aria-hidden className="w-px shrink-0 bg-foreground/20" style={{ height: laenge }} />;

/**
 * Wo die Monatsnamen stehen: am Monatsersten. Liegt er zu nah bei „Heute“, rückt sein Name knapp rechts daneben,
 * damit auch bei kurzem Zeitraum ein Monat dasteht; käme er so dem nächsten Monatsnamen zu nah, entfällt er.
 */
function monatsbeschriftungen(anfaenge: { iso: string; x: number }[]) {
  return anfaenge
    .map((m) => ({ ...m, x: Math.max(m.x, NACH_HEUTE) }))
    .filter((m, i, alle) => alle[i + 1] === undefined || alle[i + 1]!.x - m.x >= MONATSABSTAND);
}

/** Die Monatsersten innerhalb des Zeitraums, mit ihrer x-Position ab „Heute“. */
function monatsanfaenge(heute: string, zeitraum: Zeitraum, gesamt: number, achse: number) {
  const ergebnis: { iso: string; x: number }[] = [];
  for (let m = 1; m <= zeitraum; m++) {
    const erster = plusMonate(heute, m).slice(0, 8) + '01';
    const tage = tageZwischen(heute, erster);
    if (tage > 0 && tage < gesamt) ergebnis.push({ iso: erster, x: (tage / gesamt) * achse });
  }
  return ergebnis;
}

// Nur fürs Layout: Die Tage bis zu jedem Ereignis liefert das Backend.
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
