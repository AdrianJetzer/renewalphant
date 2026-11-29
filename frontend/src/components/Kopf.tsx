import { useQueryClient } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { abmelden } from '@/api/abfragen';
import { wochentagLang } from '@/lib/format';

export function Kopf({ heute }: { heute: Date }) {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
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
    <header className="flex items-center justify-between gap-4 py-6 text-sm">
      <span className="font-serif text-[26px] leading-none tracking-tight">
        Wächter<span className="text-primary">.</span>
      </span>
      <span className="flex items-center gap-4 text-muted-foreground">
        <span className="hidden sm:inline">{wochentagLang(heute)}</span>
        <button type="button" onClick={abmeldenUndWeiter} className="rounded-sm hover:text-foreground focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring">
          Abmelden
        </button>
      </span>
    </header>
  );
}
