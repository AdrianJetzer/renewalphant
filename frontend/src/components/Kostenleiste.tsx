import { motion } from 'motion/react';
import type { Vertrag } from '@/api/client';
import { chf, chfRund } from '@/lib/format';
import { kosten } from '@/lib/kosten';
import { sanft } from '@/lib/bewegung';
import { vertragsfarbe } from '@/lib/vertragsfarbe';

/** Monats- und Jahreskosten, Anzahl aktiver Verträge und ein Kostenbalken pro Vertrag. */
export function Kostenleiste({ vertraege }: { vertraege: Vertrag[] }) {
  const k = kosten(vertraege);
  const balken = [...k.mitKosten].sort((a, b) => b.monatskosten - a.monatskosten);

  return (
    <section aria-label="Kosten">
      <div className="grid grid-cols-2 gap-x-6 gap-y-6 border-y border-border py-8 sm:grid-cols-3">
        <Kennzahl className="col-span-2 sm:col-span-1" wert={chf(k.monat)} label="pro Monat" />
        <Kennzahl wert={chfRund(k.jahr)} label="pro Jahr" />
        <Kennzahl wert={String(k.anzahlAktiv)} label={k.anzahlAktiv === 1 ? 'aktiver Vertrag' : 'aktive Verträge'} />
      </div>
      <div className="mt-3 flex h-1.5 gap-[3px]">
        {balken.map((v, i) => (
          <motion.div
            key={v.id}
            title={`${v.name}: ${chf(v.monatskosten)}`}
            className="rounded-full"
            style={{ background: vertragsfarbe(v.id), flexBasis: 0 }}
            initial={{ flexGrow: 0.0001 }}
            animate={{ flexGrow: v.monatskosten }}
            transition={{ duration: 1, delay: 0.2 + i * 0.04, ease: sanft }}
          />
        ))}
      </div>
    </section>
  );
}

function Kennzahl({ wert, label, className = '' }: { wert: string; label: string; className?: string }) {
  return (
    <div className={className}>
      <div className="tabular font-serif text-[40px] leading-none tracking-tight sm:text-[44px]">{wert}</div>
      <div className="mt-2 text-[13px] text-muted-foreground">{label}</div>
    </div>
  );
}
