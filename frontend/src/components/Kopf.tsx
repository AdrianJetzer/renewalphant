import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate } from '@tanstack/react-router';
import { abmelden, einstellungenAbfrage } from '@/api/abfragen';
import { buttonVariants } from '@/components/ui/button';
import { wochentagLang } from '@/lib/format';

export function Kopf({ heute }: { heute: Date }) {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const zeitzone = useQuery(einstellungenAbfrage).data?.zeitzone;
  const abmeldenUndWeiter = async () => {
    try {
      await abmelden();
    } finally {
      // Auch wenn das Backend nicht erreichbar ist: hier ist der Nutzer abgemeldet.
      queryClient.clear();
      await navigate({ to: '/anmelden' });
    }
  };

  return (
    <header className="@container flex items-center justify-between gap-3 py-6 text-[13px] sm:gap-4 sm:text-sm">
      {/* Immer zur Startseite mit 1 Monat, auch von der Startseite mit anderer Wahl aus. */}
      <Link
        to="/"
        search={{}}
        className="rounded-sm font-serif text-[22px] leading-none tracking-tight focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring sm:text-[26px]"
      >
        Renewalphant<span className="text-primary">.</span>
      </Link>
      <span className="flex items-center gap-3 text-muted-foreground sm:gap-4">
        {/* Nur, wenn die Kopfleiste breit genug ist; manche Seiten sind schmaler als der Bildschirm. */}
        <span className="hidden whitespace-nowrap @2xl:inline">{wochentagLang(heute, zeitzone)}</span>
        {/* Von jeder Seite aus ohne Scrollen erreichbar (docs/design/startseite.md, Kopfleiste). Auf dem Handy reicht der Platz
            nur für ein rundes „+“; Tooltip und Screenreader nennen trotzdem die Aktion. */}
        <Link
          to="/vertraege/neu"
          title="Vertrag erfassen"
          aria-label="Vertrag erfassen"
          className={buttonVariants({ size: 'sm', className: 'size-8 px-0 text-base sm:h-8 sm:w-auto sm:px-3.5 sm:text-sm' })}
        >
          <span aria-hidden>
            +<span className="hidden sm:inline"> Vertrag erfassen</span>
          </span>
        </Link>
        <Link to="/einstellungen" className="rounded-sm hover:text-foreground focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring [&.active]:text-foreground">
          Einstellungen
        </Link>
        <button type="button" onClick={abmeldenUndWeiter} className="rounded-sm hover:text-foreground focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring">
          Abmelden
        </button>
      </span>
    </header>
  );
}
