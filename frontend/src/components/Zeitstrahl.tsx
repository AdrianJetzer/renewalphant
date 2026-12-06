import { useLayoutEffect, useRef, useState, useSyncExternalStore } from 'react';
import { motion } from 'motion/react';
import { Link } from '@tanstack/react-router';
import type { Ereignis } from '@/api/client';
import { datum, EREIGNIS, betragMitWaehrung, jahrKurz, monatKurz, tagImMonat } from '@/lib/format';
import { ausschnitt, istZahlung, startseitenSuche, WAHLEN, type Monatsanfang, type Wahl } from '@/lib/ausschnitt';
import { cn } from '@/lib/utils';
import { vertragsfarbe } from '@/lib/vertragsfarbe';

/** Die Texte je Wahl des Schalters. */
const TEXTE: Record<Wahl, { schalter: string; titel: string; ereignisse: string; leer: string }> = {
  1: { schalter: '1 Monat', titel: 'Der nächste Monat', ereignisse: 'Ereignisse des nächsten Monats', leer: 'Im nächsten Monat steht nichts an.' },
  4: { schalter: '4 Monate', titel: 'Die nächsten 4 Monate', ereignisse: 'Ereignisse der nächsten 4 Monate', leer: 'In den nächsten 4 Monaten steht nichts an.' },
  12: { schalter: '12 Monate', titel: 'Die nächsten 12 Monate', ereignisse: 'Ereignisse der nächsten 12 Monate', leer: 'In den nächsten 12 Monaten steht nichts an.' },
  spaeter: { schalter: 'Später', titel: 'Später', ereignisse: 'Ereignisse nach dem nächsten Monat', leer: 'Nach dem nächsten Monat steht nichts an.' },
};

/** Erst ab dieser Fensterbreite (Tailwind `sm`) steht rechts der Bereich „Später“; darunter braucht der Zeitraum den Platz. */
const BREIT_GENUG_FUER_SPAETER = '(min-width: 640px)';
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
/** Dasselbe unter „Später“, wo statt „Heute“ das breitere Startdatum („AB 06.01.“) steht. */
const NACH_STARTDATUM = 64;
/** Zwei Monatsbeschriftungen liegen mindestens so weit auseinander. */
const MONATSABSTAND = 34;
/** Dasselbe, wenn die Monatsnamen das Jahr tragen („JAN 27“). */
const MONATSABSTAND_MIT_JAHR = 50;
/** Lücke zwischen dem Ende des Zeitraums und der ersten Kachel unter „Später“. */
const SPAETER_LUECKE = 64;
/** Abstand zweier Kacheln unter „Später“: halb so weit wie in einer Reihe, sie wechseln also die Seite. */
const SPAETER_SCHRITT = KACHELABSTAND / 2;
/** Höchstens dieser Anteil der Breite gehört dem Bereich „Später“; sonst rücken seine Kacheln enger und weichen in weitere Reihen aus. */
const SPAETER_HOECHSTENS = 0.4;
/** So weit nach dem Ende des Zeitraums beginnen die gestrichelte Linie und die Beschriftung „Später“. */
const SPAETER_LINIE = 16;

/**
 * Der Zeitstrahl der Startseite mit Überschrift und Schalter für den Zeitraum (docs/design/startseite.md):
 * weisse Kacheln mit dem Datum in der Vertragsfarbe, darunter Name und Betrag bzw. Art, immer genau über bzw. unter ihrem Tag;
 * zu nahe Kacheln weichen in eine äussere Reihe aus.
 */
export function Zeitstrahl({ ereignisse, heute, wahl, waehlen }: { ereignisse: Ereignis[]; heute: string; wahl: Wahl; waehlen: (w: Wahl) => void }) {
  return (
    <section className="mt-16">
      <div className="flex flex-wrap items-end justify-between gap-x-6 gap-y-4">
        <h2 className="font-serif text-[34px] leading-none">{TEXTE[wahl].titel}</h2>
        <Schalter wert={wahl} aendern={waehlen} />
      </div>
      <Strahl ereignisse={ereignisse} heute={heute} wahl={wahl} />
    </section>
  );
}

function Schalter({ wert, aendern }: { wert: Wahl; aendern: (w: Wahl) => void }) {
  return (
    <fieldset className="flex rounded-full bg-muted p-1 text-xs font-medium">
      <legend className="sr-only">Zeitraum</legend>
      {WAHLEN.map((z) => (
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

function Strahl({ ereignisse, heute, wahl }: { ereignisse: Ereignis[]; heute: string; wahl: Wahl }) {
  const { von, aufStrahl, spaeter: alleSpaeteren, monate } = ausschnitt(ereignisse, heute, wahl);
  // Auf dem Handy fällt der Bereich rechts weg; die späteren Ereignisse zeigt dort der Schalter „Später“.
  const spaeter = useMediaQuery(BREIT_GENUG_FUER_SPAETER) ? alleSpaeteren : [];
  // Unter „Später“ beginnt der Strahl nicht heute, sondern am Ende des ersten Monats; dort steht das Startdatum.
  const istSpaeter = wahl === 'spaeter';
  const { rahmen, verfuegbar } = useVerfuegbareBreite();
  const spaeterBreite = spaeter.length === 0 ? 0 : Math.min(SPAETER_LUECKE + (spaeter.length - 1) * SPAETER_SCHRITT, verfuegbar * SPAETER_HOECHSTENS);
  const spaeterSchritt = spaeter.length < 2 ? 0 : Math.min(SPAETER_SCHRITT, (spaeterBreite - SPAETER_LUECKE) / (spaeter.length - 1));
  const achse = Math.max(0, verfuegbar - LINKS - RAND - spaeterBreite);
  const spaeterAb = LINKS + achse + SPAETER_LUECKE;
  const platziert = inReihen([
    ...aufStrahl.map((e) => ({ ...e, x: LINKS + e.anteil * achse, imZeitraum: true })),
    ...spaeter.map((e, i) => ({ ...e, x: spaeterAb + i * spaeterSchritt, imZeitraum: false })),
  ]);
  const reihenOben = Math.max(1, ...platziert.filter((e) => e.oben).map((e) => e.reihe + 1));
  const reihenUnten = Math.max(1, ...platziert.filter((e) => !e.oben).map((e) => e.reihe + 1));
  const linie = OBEN + (reihenOben - 1) * REIHE;
  const hoehe = linie + UNTEN + (reihenUnten - 1) * REIHE;
  const breite = LINKS + achse + spaeterBreite + RAND;

  return (
    <div ref={rahmen} className="mt-6">
      <div className="relative" style={{ width: breite, height: hoehe }} role="list" aria-label={spaeter.length > 0 ? `${TEXTE[wahl].ereignisse} und Späteres` : TEXTE[wahl].ereignisse}>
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
          {istSpaeter ? `ab ${datum(von).slice(0, 6)}` : 'Heute'}
        </span>
        {monatsbeschriftungen(monate, achse, istSpaeter ? NACH_STARTDATUM : NACH_HEUTE).map((m) => (
            <span
              key={m.iso}
              aria-hidden
              className="absolute -translate-x-1/2 text-[10px] font-semibold uppercase tracking-wider text-muted-foreground"
              style={{ left: LINKS + m.x, top: linie + 8 }}
            >
              {monatKurz(m.iso)}
              {m.mitJahr && ` ${jahrKurz(m.iso)}`}
            </span>
          ))}
        {/* Leer nur, wenn auch unter „Später“ nichts steht. */}
        {platziert.length === 0 && (
          <p className="absolute text-sm text-muted-foreground" style={{ left: 0, top: linie + 40 }}>
            {TEXTE[wahl].leer}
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
              // Mit der Wahl im Schlüssel blenden die Kacheln nach einem Wechsel neu ein; der Strahl selbst bleibt und behält seine Breite.
              key={`${wahl}-${e.vertragId}-${e.art}`}
              role="listitem"
              initial={{ opacity: 0, y: e.oben ? -8 : 8 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ type: 'spring', stiffness: 260, damping: 24, delay: 0.2 + k * 0.07 }}
              className="absolute flex -translate-x-1/2 flex-col items-center gap-1"
              // Innere Reihen liegen über den Verbindern äusserer Reihen, die an ihnen vorbei zur Linie laufen.
              style={{ ...(e.oben ? { bottom: hoehe - linie + 8 } : { top: linie + 26 }), left: e.x, zIndex: 100 - e.reihe }}
            >
              {!e.oben && verbinder}
              {/* Kachel und Beschriftung führen zusammen zu „Vertrag bearbeiten“; die Wahl reist mit, damit es danach hierher zurückgeht. */}
              <Link
                to="/vertraege/$id"
                params={{ id: e.vertragId }}
                search={{ zurueck: startseitenSuche(wahl).zeitraum }}
                title={`${e.name} bearbeiten`}
                className={cn(
                  'flex items-center gap-1 rounded-2xl transition-transform duration-200 hover:-translate-y-0.5',
                  'focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-ring',
                  e.oben ? 'flex-col' : 'flex-col-reverse',
                )}
              >
                <Beschriftung ereignis={e} />
                <Kachel ereignis={e} mitJahr={istSpaeter || !e.imZeitraum} />
              </Link>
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
    <div className="rounded bg-background px-0.5 text-center text-[11px] leading-tight" style={{ maxWidth: KACHELABSTAND }}>
      <div className="truncate font-semibold">{ereignis.name}</div>
      <div className="truncate text-muted-foreground">
        {/* Bei einer Zahlung steht dort nur der Betrag; der Screenreader soll trotzdem die Art hören. */}
        {istZahlung(ereignis) && <span className="sr-only">{EREIGNIS[ereignis.art]} </span>}
        {zweiteZeile(ereignis)}
      </div>
    </div>
  );
}

/** Bei einer Zahlung der Betrag, sonst die Art („kündbar bis“, „verlängert sich“ …). */
const zweiteZeile = (e: Ereignis) => (istZahlung(e) ? (e.betrag === null ? '' : betragMitWaehrung(e.betrag, e.waehrung)) : EREIGNIS[e.art]);

/** Die Breite des Rahmens, gemessen vor dem ersten Zeichnen und bei jeder Grössenänderung. Der Strahl passt sich ihr an und scrollt nie. */
function useVerfuegbareBreite() {
  const rahmen = useRef<HTMLDivElement>(null);
  const [verfuegbar, setVerfuegbar] = useState(0);
  useLayoutEffect(() => {
    const element = rahmen.current;
    if (!element) return;
    setVerfuegbar(element.clientWidth);
    const beobachter = new ResizeObserver(([eintrag]) => setVerfuegbar(eintrag!.contentRect.width));
    beobachter.observe(element);
    return () => beobachter.disconnect();
  }, []);
  return { rahmen, verfuegbar };
}

/** Ob die Media-Query [abfrage] gerade zutrifft; folgt Änderungen der Fenstergrösse. */
function useMediaQuery(abfrage: string) {
  return useSyncExternalStore(
    (melden) => {
      const liste = window.matchMedia(abfrage);
      liste.addEventListener('change', melden);
      return () => liste.removeEventListener('change', melden);
    },
    () => window.matchMedia(abfrage).matches,
  );
}

const Verbinder = ({ laenge }: { laenge: number }) => <span aria-hidden className="w-px shrink-0 bg-foreground/20" style={{ height: laenge }} />;

/**
 * Wo die Monatsnamen stehen: am Monatsersten. Liegt er zu nah beim Anfang, rückt sein Name knapp rechts daneben,
 * damit auch bei kurzem Zeitraum ein Monat dasteht. Von links nach rechts bleibt jeder Name, der vom zuletzt gezeigten
 * genug Abstand hat; so bleiben auch auf schmalem Strahl regelmässig Monate stehen. Mit Jahr ist der Name breiter.
 */
function monatsbeschriftungen(monate: Monatsanfang[], achse: number, abAnfang: number) {
  const gezeigt: (Monatsanfang & { x: number })[] = [];
  for (const m of monate) {
    const x = Math.max(m.anteil * achse, abAnfang);
    const vorige = gezeigt.at(-1);
    if (vorige === undefined || x - vorige.x >= (m.mitJahr ? MONATSABSTAND_MIT_JAHR : MONATSABSTAND)) gezeigt.push({ ...m, x });
  }
  return gezeigt;
}
