import { Link } from '@tanstack/react-router';
import { motion } from 'motion/react';
import type { Vertrag } from '@/api/client';
import { buttonVariants } from '@/components/ui/button';
import { sanft } from '@/lib/bewegung';
import { betragMitWaehrung, kurzinfo, summe as summeText } from '@/lib/format';
import { vertragsfarbe } from '@/lib/vertragsfarbe';
import { istWebseite } from '@/lib/webseite';
import { Abzeichen } from './Abzeichen';
import { BearbeitenIcon, WebseiteIcon } from './Icons';
import { Monogramm } from './Monogramm';

const symbolknopf = buttonVariants({ variant: 'ghost', size: 'icon', className: 'text-muted-foreground hover:text-foreground' });

/**
 * Eine sachliche Liste von Verträgen, Zeilen statt Karten.
 * [summe] sind die Monatskosten der Liste in CHF, wie sie das Backend in der Übersicht liefert, samt der Angabe, ob umgerechnet
 * wurde; ohne sie keine Summe (Archiv).
 * Die Zeile selbst ist nicht klickbar: Rechts öffnen zwei Symbole die Webseite des Anbieters (neuer Tab) und den Vertrag.
 */
export function Liste({ titel, vertraege, summe }: { titel: string; vertraege: Vertrag[]; summe?: { chf: number; umgerechnet: boolean } }) {
  return (
    <section className="mt-16">
      <div className="flex items-baseline justify-between gap-4">
        <h2 className="font-serif text-[34px] leading-none">{titel}</h2>
        {summe !== undefined && <span className="tabular text-sm text-muted-foreground">{summeText(summe.chf, summe.umgerechnet)} / Monat</span>}
      </div>
      <ul className="mt-5">
        {vertraege.map((v, i) => (
          <motion.li
            key={v.id}
            initial={{ opacity: 0, y: 8 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ delay: i * 0.05, duration: 0.5, ease: sanft }}
            className="relative border-t border-border"
          >
            {v.fortschritt !== null && (
              <span
                aria-hidden
                className="absolute -top-px left-0 h-px"
                style={{ width: `${v.fortschritt * 100}%`, background: vertragsfarbe(v.id) }}
              />
            )}
            <div className="flex items-center gap-4 py-4">
              <Monogramm id={v.id} name={v.name} />
              <div className="min-w-0 flex-1">
                <div className="truncate font-medium">{v.name}</div>
                {/* Auf dem Handy URL und Kurzinfo untereinander, sonst nebeneinander. Die URL wird gekürzt, die Kurzinfo nie. */}
                <div className="flex min-w-0 flex-col text-[13px] leading-snug text-muted-foreground sm:flex-row sm:items-baseline sm:gap-1">
                  <span className="truncate">{v.anbieter}</span>
                  <span className="sm:shrink-0">
                    <span className="hidden sm:inline">· </span>
                    {v.status === 'GEKUENDIGT' ? <Abzeichen>{kurzinfo(v)}</Abzeichen> : kurzinfo(v)}
                  </span>
                </div>
              </div>
              <div className="flex shrink-0 items-center">
                {istWebseite(v.anbieter) && (
                  <a
                    href={v.anbieter}
                    target="_blank"
                    rel="noopener noreferrer"
                    title={`Webseite von ${v.name} öffnen`}
                    className={symbolknopf}
                  >
                    <WebseiteIcon />
                  </a>
                )}
                <Link to="/vertraege/$id" params={{ id: v.id }} title={`${v.name} bearbeiten`} className={symbolknopf}>
                  <BearbeitenIcon />
                </Link>
              </div>
              {v.status !== 'BEENDET' && (
                <div className="text-right">
                  <div className="tabular font-medium">{betragMitWaehrung(v.monatskosten, v.waehrung)}</div>
                  <div className="text-[11px] text-muted-foreground">pro Monat</div>
                </div>
              )}
            </div>
          </motion.li>
        ))}
      </ul>
    </section>
  );
}
