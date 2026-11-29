import { useState, type ReactNode } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Eingabefehler, kuendigen, kuendigungZuruecknehmen, vertragAbfrage } from '@/api/abfragen';
import type { Vertrag } from '@/api/client';
import { Abzeichen } from '@/components/Abzeichen';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { kurzinfo } from '@/lib/format';

/**
 * Kündigung erfassen, mit vorgeschlagenem Termin, oder zurücknehmen.
 * Ob das Formular offen ist, bestimmt die Vertragsseite, damit auch das Kündigungsschreiben es öffnen kann.
 */
export function KuendigungAbschnitt({ vertrag, offen, setOffen }: { vertrag: Vertrag; offen: boolean; setOffen: (offen: boolean) => void }) {
  const queryClient = useQueryClient();
  // Bei Laufzeitverträgen ist das aktuelle Laufzeitende der Vorschlag, eine Subscription hat keinen.
  const [termin, setTermin] = useState(vertrag.laufzeitende ?? '');

  const aktualisieren = (neu: Vertrag) => {
    queryClient.setQueryData(vertragAbfrage(neu.id).queryKey, neu);
    return queryClient.invalidateQueries({ queryKey: ['vertraege'] });
  };
  const erfassen = useMutation({
    mutationFn: () => kuendigen(vertrag.id, termin || undefined),
    onSuccess: async (neu) => {
      setOffen(false);
      await aktualisieren(neu);
    },
  });
  const zuruecknehmen = useMutation({ mutationFn: () => kuendigungZuruecknehmen(vertrag.id), onSuccess: aktualisieren });
  const fehler = erfassen.error instanceof Eingabefehler ? erfassen.error.fehler.kuendigungstermin : erfassen.error?.message;

  if (vertrag.status === 'BEENDET') {
    return <Rahmen><Abzeichen>{kurzinfo(vertrag)}</Abzeichen></Rahmen>;
  }

  if (vertrag.status === 'GEKUENDIGT') {
    return (
      <Rahmen>
        <div className="flex flex-wrap items-center justify-between gap-3">
          <Abzeichen>{kurzinfo(vertrag)}</Abzeichen>
          <Button variant="outline" size="sm" disabled={zuruecknehmen.isPending} onClick={() => zuruecknehmen.mutate()}>
            Kündigung zurücknehmen
          </Button>
        </div>
        {zuruecknehmen.isError && <p className="mt-2 text-sm text-destructive">{zuruecknehmen.error.message}</p>}
      </Rahmen>
    );
  }

  if (!offen) {
    return (
      <Rahmen>
        <Button variant="outline" size="sm" onClick={() => setOffen(true)}>
          Kündigung erfassen
        </Button>
      </Rahmen>
    );
  }

  return (
    <Rahmen>
      <form
        className="grid gap-3"
        onSubmit={(e) => {
          e.preventDefault();
          erfassen.mutate();
        }}
      >
        <Label htmlFor="kuendigungstermin">Kündigungstermin</Label>
        <p className="-mt-1 text-[13px] text-muted-foreground">
          {vertrag.laufzeitende ? 'Vorgeschlagen ist das aktuelle Laufzeitende.' : 'Der Tag, an dem der Vertrag endet.'}
        </p>
        <Input id="kuendigungstermin" type="date" value={termin} onChange={(e) => setTermin(e.target.value)} aria-invalid={!!fehler} />
        {fehler && <p className="text-sm text-destructive">{fehler}</p>}
        <div className="flex flex-wrap gap-3 pt-1">
          <Button type="submit" size="sm" disabled={erfassen.isPending}>
            Kündigung erfassen
          </Button>
          <Button type="button" size="sm" variant="ghost" onClick={() => setOffen(false)}>
            Abbrechen
          </Button>
        </div>
      </form>
    </Rahmen>
  );
}

function Rahmen({ children }: { children: ReactNode }) {
  return <section className="mb-10 rounded-2xl border border-border bg-card/50 p-4">{children}</section>;
}
