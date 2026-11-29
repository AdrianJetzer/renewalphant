import { Link } from '@tanstack/react-router';
import { motion } from 'motion/react';
import type { Vertrag } from '@/api/client';
import { sanft } from '@/lib/bewegung';
import { chf, kurzinfo } from '@/lib/format';
import { summeMonatskosten } from '@/lib/kosten';
import { vertragsfarbe } from '@/lib/vertragsfarbe';
import { Monogramm } from './Monogramm';

/** Eine sachliche Liste von Verträgen, Zeilen statt Karten. */
export function Liste({ titel, vertraege }: { titel: string; vertraege: Vertrag[] }) {
  const summe = summeMonatskosten(vertraege);
  return (
    <section className="mt-16">
      <div className="flex items-baseline justify-between gap-4">
        <h2 className="font-serif text-[34px] leading-none">{titel}</h2>
        <span className="tabular text-sm text-muted-foreground">{chf(summe)} / Monat</span>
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
            <Link to="/vertraege/$id" params={{ id: v.id }} className="group flex items-center gap-4 py-4 outline-none focus-visible:bg-foreground/5">
              <Monogramm id={v.id} name={v.name} />
              <div className="min-w-0 flex-1 transition-transform duration-300 group-hover:translate-x-1">
                <div className="truncate font-medium">{v.name}</div>
                <div className="text-[13px] leading-snug text-muted-foreground">
                  {v.anbieter} · {kurzinfo(v)}
                </div>
              </div>
              <div className="text-right">
                <div className="tabular font-medium">{chf(v.monatskosten)}</div>
                <div className="text-[11px] text-muted-foreground">pro Monat</div>
              </div>
            </Link>
          </motion.li>
        ))}
      </ul>
    </section>
  );
}
