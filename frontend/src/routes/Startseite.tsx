import { useQuery } from '@tanstack/react-query';
import { Link } from '@tanstack/react-router';
import { archivAbfrage, vertraegeAbfrage } from '@/api/abfragen';
import { Kopf } from '@/components/Kopf';
import { Kostenleiste } from '@/components/Kostenleiste';
import { Liste } from '@/components/Liste';
import { buttonVariants } from '@/components/ui/button';

export function Startseite() {
  const vertraege = useQuery(vertraegeAbfrage);
  const archiv = useQuery(archivAbfrage);
  const laufend = vertraege.data ?? [];
  const subscriptions = laufend.filter((v) => v.gruppe === 'SUBSCRIPTION');
  const laufzeitvertraege = laufend.filter((v) => v.gruppe === 'LAUFZEITVERTRAG');

  return (
    <div className="mx-auto min-h-screen max-w-4xl px-5 pb-36 sm:px-8">
      <Kopf heute={new Date()} />
      <main className="pt-6 sm:pt-10">
        {vertraege.isError && <p className="text-muted-foreground">Verträge konnten nicht geladen werden.</p>}
        {vertraege.data?.length === 0 && <LeererZustand />}
        {vertraege.data && vertraege.data.length > 0 && (
          <>
            <Kostenleiste vertraege={vertraege.data} />
            {subscriptions.length > 0 && <Liste titel="Subscriptions" vertraege={subscriptions} />}
            {laufzeitvertraege.length > 0 && <Liste titel="Verträge" vertraege={laufzeitvertraege} />}
            <div className="mt-12">
              <Link to="/vertraege/neu" className={buttonVariants({ variant: 'outline' })}>
                Vertrag erfassen
              </Link>
            </div>
          </>
        )}
        {archiv.data && (
          <Link to="/archiv" className="group mt-14 flex w-fit items-center gap-2 text-sm text-muted-foreground hover:text-foreground">
            Archiv · {archiv.data.length} {archiv.data.length === 1 ? 'beendeter Vertrag' : 'beendete Verträge'}
            <span className="transition-transform group-hover:translate-x-1">→</span>
          </Link>
        )}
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
      <Link to="/vertraege/neu" className={buttonVariants({ className: 'mt-8' })}>
        Ersten Vertrag erfassen
      </Link>
    </section>
  );
}
