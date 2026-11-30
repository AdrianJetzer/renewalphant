import { Link } from '@tanstack/react-router';
import { motion } from 'motion/react';
import type { Frist } from '@/api/client';
import { sanft } from '@/lib/bewegung';
import { datum, EREIGNIS, betragMitWaehrung, tageWort } from '@/lib/format';
import { vertragsfarbe } from '@/lib/vertragsfarbe';
import { cn } from '@/lib/utils';

/**
 * Die schwarze Karte zuoberst (docs/design/startseite.md, Variante G), im hellen wie im dunklen Thema:
 * links die nächste Frist als grosse Zahl, rechts „Als Nächstes“ mit den nächsten vier Fristen.
 */
export function Kopfkarte({ fristen }: { fristen: Frist[] }) {
  const naechste = fristen[0];
  if (!naechste) return null;
  return (
    <motion.section
      aria-label="Nächste Frist"
      initial={{ opacity: 0, y: 12 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.7, ease: sanft }}
      className="relative grid gap-6 overflow-hidden rounded-[24px] bg-[#121016] p-5 text-[#ECE8F2] shadow-[0_30px_60px_-30px_rgba(18,16,22,0.7)] ring-1 ring-white/[0.06] sm:p-7 md:grid-cols-[1.05fr_1fr] md:gap-8 dark:bg-[#0B0A0E] dark:ring-white/10"
    >
      <div
        aria-hidden
        className={cn('pointer-events-none absolute -left-24 -top-24 size-80 rounded-full blur-3xl', naechste.dringend ? 'bg-violet-600/25' : 'bg-violet-600/10')}
      />
      <Fokus frist={naechste} />
      <AlsNaechstes fristen={fristen.slice(0, 4)} />
    </motion.section>
  );
}

/** Die Texte der Kopfkarte je nach Art der Frist: „um Fitnesspark zu kündigen.“ bzw. „bis Boulderhalle ausläuft.“ */
const TEXTE: Record<Frist['art'], { dringend: string; vor: string; nach: string }> = {
  KUENDIGUNGSSTICHTAG: { dringend: 'Am dringendsten', vor: 'um ', nach: ' zu kündigen.' },
  LAUFZEITENDE: { dringend: 'Läuft bald aus', vor: 'bis ', nach: ' ausläuft.' },
};

function Fokus({ frist }: { frist: Frist }) {
  const texte = TEXTE[frist.art];
  // Nur eine Verlängerung lässt sich durch Kündigen abwenden; ein Laufzeitende kommt von selbst.
  const { verlaengerung } = frist;
  const label = frist.dringend ? texte.dringend : 'Alles im Griff · nächste Frist';
  return (
    <div className="relative min-w-0">
      <p className={cn('flex items-center gap-2 text-[11px] font-medium uppercase tracking-[0.22em]', frist.dringend ? 'text-violet-400' : 'text-stone-400')}>
        <span className="relative flex size-2">
          {frist.dringend && <span className="absolute inset-0 rounded-full bg-violet-400 opacity-60 motion-safe:animate-ping" />}
          <span className={cn('relative size-2 rounded-full', frist.dringend ? 'bg-violet-400' : 'bg-emerald-400')} />
        </span>
        {label}
      </p>
      <div className="mt-2 flex items-end gap-2.5">
        <span className={cn('tabular font-serif text-[72px] leading-[0.8] tracking-tight sm:text-[96px]', frist.dringend && 'text-violet-400')}>
          {frist.tage}
        </span>
        <span className="pb-1.5 text-xs uppercase tracking-[0.2em] text-stone-400">{tageWort(frist.tage)}</span>
      </div>
      <h1 className="mt-3 font-serif text-[24px] leading-[1.1] break-words sm:text-[28px]">
        {texte.vor}
        <em className="italic">{frist.name}</em>
        {texte.nach}
      </h1>
      <p className="mt-2 max-w-md text-[14px] leading-relaxed text-stone-400">
        {verlaengerung
          ? `Kündigungsstichtag ${datum(frist.datum)}. Sonst verlängert bis ${datum(verlaengerung.bis)} – ${betragMitWaehrung(verlaengerung.kosten, frist.waehrung)} mehr.`
          : `Laufzeitende ${datum(frist.datum)}. Keine Kündigung nötig.`}
      </p>
      {verlaengerung && frist.dringend && (
        <div className="mt-4 flex flex-wrap gap-2.5">
          <Link
            to="/vertraege/$id"
            params={{ id: frist.vertragId }}
            search={{ schreiben: true }}
            className="rounded-full bg-violet-500 px-4 py-2 text-sm font-semibold text-white shadow-[0_6px_24px_-6px_rgba(139,92,246,0.7)] transition hover:-translate-y-0.5 hover:bg-violet-400 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-violet-400"
          >
            Kündigungsschreiben erzeugen
          </Link>
          <Link
            to="/vertraege/$id"
            params={{ id: frist.vertragId }}
            search={{ kuendigen: true }}
            className="rounded-full border border-white/20 px-4 py-2 text-sm font-semibold transition hover:bg-white/5 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-violet-400"
          >
            Kündigung erfassen
          </Link>
        </div>
      )}
    </div>
  );
}

function AlsNaechstes({ fristen }: { fristen: Frist[] }) {
  return (
    <div className="relative min-w-0">
      <h2 className="text-[11px] font-medium uppercase tracking-[0.22em] text-stone-400">Als Nächstes</h2>
      <ol className="mt-2">
        {fristen.map((f, k) => (
          <motion.li
            key={f.vertragId}
            initial={{ opacity: 0, x: 10 }}
            animate={{ opacity: 1, x: 0 }}
            transition={{ delay: 0.25 + k * 0.07, duration: 0.5, ease: sanft }}
            className={cn(k > 0 && 'border-t border-white/10')}
          >
            <Link to="/vertraege/$id" params={{ id: f.vertragId }} className="flex items-center gap-3 py-2 outline-none focus-visible:bg-white/5">
              <div className={cn('grid size-11 shrink-0 place-items-center rounded-xl text-center leading-none', f.dringend ? 'bg-violet-500 text-white' : 'bg-white/[0.07]')}>
                <div>
                  <div className="tabular font-serif text-[20px]">{f.tage}</div>
                  <div className={cn('mt-0.5 text-[9px] uppercase tracking-wider', f.dringend ? 'opacity-70' : 'text-stone-400')}>{tageWort(f.tage)}</div>
                </div>
              </div>
              <div className="min-w-0 flex-1">
                <div className="truncate text-sm font-medium">{f.name}</div>
                <div className="text-[12px] text-stone-400">
                  {EREIGNIS[f.art]} {datum(f.datum)}
                </div>
              </div>
              <span aria-hidden className="size-2 shrink-0 rounded-full" style={{ background: vertragsfarbe(f.vertragId) }} />
            </Link>
          </motion.li>
        ))}
      </ol>
    </div>
  );
}
