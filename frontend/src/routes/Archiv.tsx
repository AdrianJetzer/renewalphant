import { useQuery } from '@tanstack/react-query';
import { Link } from '@tanstack/react-router';
import { archivAbfrage } from '@/api/abfragen';
import { Kopf } from '@/components/Kopf';
import { Liste } from '@/components/Liste';

/** Die beendeten Verträge. Sie bleiben sichtbar, zählen aber nicht mehr zu den Kosten. */
export function Archiv() {
  const archiv = useQuery(archivAbfrage);
  return (
    <div className="mx-auto min-h-screen max-w-4xl px-5 pb-36 sm:px-8">
      <Kopf heute={new Date()} />
      <Link to="/" className="text-sm text-muted-foreground hover:text-foreground">
        ← Übersicht
      </Link>
      {archiv.isError && <p className="mt-8 text-muted-foreground">{archiv.error.message}</p>}
      {archiv.data?.length === 0 && <p className="mt-8 text-muted-foreground">Noch keine beendeten Verträge.</p>}
      {!!archiv.data?.length && <Liste titel="Archiv" vertraege={archiv.data} ohneSumme />}
    </div>
  );
}
