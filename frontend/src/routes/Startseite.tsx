import { useQuery } from '@tanstack/react-query';
import { vertraegeAbfrage } from '@/api/abfragen';
import { Kopf } from '@/components/Kopf';

export function Startseite() {
  const vertraege = useQuery(vertraegeAbfrage);

  return (
    <div className="mx-auto min-h-screen max-w-4xl px-5 pb-36 sm:px-8">
      <Kopf heute={new Date()} />
      <main className="pt-6 sm:pt-10">
        {vertraege.isError && <p className="text-muted-foreground">Verträge konnten nicht geladen werden.</p>}
        {vertraege.data?.length === 0 && <LeererZustand />}
      </main>
    </div>
  );
}

function LeererZustand() {
  return (
    <section className="rounded-[28px] border border-dashed border-border px-6 py-20 text-center sm:py-28">
      <h1 className="font-serif text-[40px] leading-none sm:text-[56px]">
        Noch keine <em className="italic text-primary">Verträge</em>
      </h1>
      <p className="mx-auto mt-5 max-w-sm text-[15px] leading-relaxed text-muted-foreground">
        Sobald du einen Vertrag erfasst, wacht die App über seine Fristen.
      </p>
    </section>
  );
}
