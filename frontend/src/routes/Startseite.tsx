import { useQuery } from '@tanstack/react-query';
import { Link } from '@tanstack/react-router';
import { archivAbfrage, uebersichtAbfrage, vertraegeAbfrage } from '@/api/abfragen';
import { Kopf } from '@/components/Kopf';
import { Kopfkarte } from '@/components/Kopfkarte';
import { Kostenleiste } from '@/components/Kostenleiste';
import { Liste } from '@/components/Liste';
import { Zeitstrahl } from '@/components/Zeitstrahl';
import { buttonVariants } from '@/components/ui/button';

/** Startseite nach Variante G (docs/design/startseite.md): Kopfkarte, Zeitstrahl, dann Kosten und Listen. */
export function Startseite() {
  const vertraege = useQuery(vertraegeAbfrage);
  const uebersicht = useQuery(uebersichtAbfrage);
  const archiv = useQuery(archivAbfrage);
  const laufend = vertraege.data ?? [];
  const subscriptions = laufend.filter((v) => v.gruppe === 'SUBSCRIPTION');
  const laufzeitvertraege = laufend.filter((v) => v.gruppe === 'LAUFZEITVERTRAG');
  const u = uebersicht.data;

  return (
    <div className="mx-auto min-h-screen max-w-4xl px-5 pb-36 sm:px-8">
      <Kopf heute={new Date()} />
      <main className="pt-6 sm:pt-10">
        {vertraege.isError && <p className="text-muted-foreground">{vertraege.error.message}</p>}
        {uebersicht.isError && <p className="text-muted-foreground">{uebersicht.error.message}</p>}
        {vertraege.data?.length === 0 && <LeererZustand />}
        {laufend.length > 0 && (
          <>
            {u && <Kopfkarte fristen={u.fristen} />}
            {u && (
              <section className="mt-16">
                <h2 className="font-serif text-[34px] leading-none">Die nächsten 12 Monate</h2>
                <Zeitstrahl ereignisse={u.ereignisse} heute={u.heute} />
              </section>
            )}
            {u && (
              <div className="mt-16">
                <Kostenleiste kosten={u.kosten} vertraege={laufend} />
              </div>
            )}
            {subscriptions.length > 0 && <Liste titel="Subscriptions" vertraege={subscriptions} summe={u && { chf: u.kosten.subscriptions, umgerechnet: u.kosten.umgerechnet.subscriptions }} />}
            {laufzeitvertraege.length > 0 && <Liste titel="Verträge" vertraege={laufzeitvertraege} summe={u && { chf: u.kosten.laufzeitvertraege, umgerechnet: u.kosten.umgerechnet.laufzeitvertraege }} />}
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
