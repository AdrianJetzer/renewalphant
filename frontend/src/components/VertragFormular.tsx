import { useState, type FormEvent, type ReactNode } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { Eingabefehler, vertragSpeichern } from '@/api/abfragen';
import type { Vertrag, VertragEingabe, Zahlungsintervall } from '@/api/client';
import { Button } from '@/components/ui/button';
import { feldKlassen, Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { heuteIso, ZAHLUNGSINTERVALL } from '@/lib/format';
import { cn } from '@/lib/utils';

/** Bei einer Subscription gibt es keine einmalige Zahlung. */
const INTERVALLE: Zahlungsintervall[] = ['MONATLICH', 'QUARTALSWEISE', 'HALBJAEHRLICH', 'JAEHRLICH'];

type Werte = {
  name: string;
  anbieter: string;
  notiz: string;
  vertragsbeginn: string;
  betrag: string;
  zahlungsintervall: Zahlungsintervall;
};

const ausVertrag = (v?: Vertrag): Werte => ({
  name: v?.name ?? '',
  anbieter: v?.anbieter ?? '',
  notiz: v?.notiz ?? '',
  vertragsbeginn: v?.vertragsbeginn ?? heuteIso(),
  betrag: v ? v.betrag.toFixed(2) : '',
  zahlungsintervall: v?.zahlungsintervall ?? 'MONATLICH',
});

/**
 * Schweizer schreiben Beträge auch mit Komma oder Apostroph: „1'068,50“ → 1068.5.
 * Leer oder unlesbar ergibt NaN; das wird als JSON null verschickt und vom Backend als fehlend gemeldet.
 */
const betragLesen = (text: string) => {
  const bereinigt = text.replace(/['’\s]/g, '').replace(',', '.');
  return bereinigt === '' ? Number.NaN : Number(bereinigt);
};

function zuEingabe(w: Werte): VertragEingabe {
  return {
    name: w.name,
    anbieter: w.anbieter,
    notiz: w.notiz.trim() || null,
    vertragsbeginn: w.vertragsbeginn,
    betrag: betragLesen(w.betrag),
    zahlungsintervall: w.zahlungsintervall,
    laufzeitmodell: { art: 'JEDERZEIT_KUENDBAR' },
  };
}

export function VertragFormular({ vertrag }: { vertrag?: Vertrag }) {
  const [werte, setWerte] = useState(() => ausVertrag(vertrag));
  const queryClient = useQueryClient();
  const navigate = useNavigate();

  const speichern = useMutation({
    mutationFn: (eingabe: VertragEingabe) => vertragSpeichern(vertrag?.id, eingabe),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['vertraege'] });
      await navigate({ to: '/' });
    },
  });
  const fehler = speichern.error instanceof Eingabefehler ? speichern.error.fehler : {};

  const setzen = (feld: keyof Werte) => (e: { target: { value: string } }) => setWerte((w) => ({ ...w, [feld]: e.target.value }));
  const absenden = (e: FormEvent) => {
    e.preventDefault();
    speichern.mutate(zuEingabe(werte));
  };

  return (
    <form onSubmit={absenden} noValidate className="grid gap-6">
      <Feld id="name" label="Name" fehler={fehler.name}>
        <Input id="name" value={werte.name} onChange={setzen('name')} autoComplete="off" aria-invalid={!!fehler.name} placeholder="z. B. Netflix" />
      </Feld>
      <Feld id="anbieter" label="Anbieter" fehler={fehler.anbieter}>
        <Input id="anbieter" value={werte.anbieter} onChange={setzen('anbieter')} autoComplete="off" aria-invalid={!!fehler.anbieter} />
      </Feld>

      <div className="grid gap-6 sm:grid-cols-2">
        <Feld id="betrag" label="Betrag in CHF" fehler={fehler.betrag}>
          <Input id="betrag" inputMode="decimal" value={werte.betrag} onChange={setzen('betrag')} aria-invalid={!!fehler.betrag} placeholder="0.00" className="tabular" />
        </Feld>
        <Feld id="zahlungsintervall" label="Zahlungsintervall" fehler={fehler.zahlungsintervall}>
          <select
            id="zahlungsintervall"
            value={werte.zahlungsintervall}
            onChange={setzen('zahlungsintervall')}
            aria-invalid={!!fehler.zahlungsintervall}
            className={cn(feldKlassen, 'h-11 appearance-none bg-[length:16px] bg-[right_0.875rem_center] bg-no-repeat pr-10', 'bg-[url("data:image/svg+xml,%3Csvg%20xmlns%3D%22http%3A//www.w3.org/2000/svg%22%20viewBox%3D%220%200%2024%2024%22%20fill%3D%22none%22%20stroke%3D%22%2378716c%22%20stroke-width%3D%222%22%3E%3Cpath%20d%3D%22m6%209%206%206%206-6%22/%3E%3C/svg%3E")]')}
          >
            {INTERVALLE.map((i) => (
              <option key={i} value={i}>
                {ZAHLUNGSINTERVALL[i]}
              </option>
            ))}
          </select>
        </Feld>
      </div>

      <Feld id="vertragsbeginn" label="Vertragsbeginn" fehler={fehler.vertragsbeginn}>
        <Input id="vertragsbeginn" type="date" value={werte.vertragsbeginn} onChange={setzen('vertragsbeginn')} aria-invalid={!!fehler.vertragsbeginn} />
      </Feld>

      <div className="rounded-lg border border-border px-3.5 py-3 text-sm">
        <span className="text-muted-foreground">Laufzeitmodell</span> · jederzeit kündbar
        {fehler['laufzeitmodell.art'] && <p className="mt-1 text-destructive">{fehler['laufzeitmodell.art']}</p>}
      </div>

      <Feld id="notiz" label="Notiz" optional fehler={fehler.notiz}>
        <Textarea id="notiz" value={werte.notiz} onChange={setzen('notiz')} />
      </Feld>

      {speichern.isError && !(speichern.error instanceof Eingabefehler) && (
        <p role="alert" className="text-sm text-destructive">
          {speichern.error.message}
        </p>
      )}

      <div className="flex flex-wrap gap-3 pt-2">
        <Button type="submit" disabled={speichern.isPending}>
          {vertrag ? 'Änderungen speichern' : 'Vertrag erfassen'}
        </Button>
        <Button type="button" variant="ghost" onClick={() => navigate({ to: '/' })}>
          Abbrechen
        </Button>
      </div>
    </form>
  );
}

function Feld({ id, label, optional, fehler, children }: { id: string; label: string; optional?: boolean; fehler?: string; children: ReactNode }) {
  return (
    <div className="grid gap-2">
      <Label htmlFor={id}>
        {label}
        {optional && <span className="font-normal text-muted-foreground"> · optional</span>}
      </Label>
      {children}
      {fehler && (
        <p id={`${id}-fehler`} className="text-sm text-destructive">
          {fehler}
        </p>
      )}
    </div>
  );
}
