import { useState, type FormEvent, type ReactNode } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { Eingabefehler, vertragSpeichern } from '@/api/abfragen';
import type { Kuendigungsfrist, Laufzeitmodell, Vertrag, VertragEingabe, Zahlungsintervall } from '@/api/client';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { NativeSelect } from '@/components/ui/native-select';
import { Textarea } from '@/components/ui/textarea';
import { heuteIso, ZAHLUNGSINTERVALL } from '@/lib/format';
import { cn } from '@/lib/utils';

type Art = Laufzeitmodell['art'];

const LAUFZEITMODELLE: { art: Art; titel: string; text: string }[] = [
  { art: 'JEDERZEIT_KUENDBAR', titel: 'Jederzeit kündbar', text: 'läuft, bis du kündigst' },
  { art: 'BEFRISTET', titel: 'Befristet', text: 'endet von selbst' },
  { art: 'AUTOMATISCHE_VERLAENGERUNG', titel: 'Automatische Verlängerung', text: 'verlängert sich ohne Kündigung' },
];

/** „Einmalig“ gibt es nur bei befristeten Verträgen. */
const intervalle = (art: Art): Zahlungsintervall[] =>
  art === 'BEFRISTET'
    ? ['MONATLICH', 'QUARTALSWEISE', 'HALBJAEHRLICH', 'JAEHRLICH', 'EINMALIG']
    : ['MONATLICH', 'QUARTALSWEISE', 'HALBJAEHRLICH', 'JAEHRLICH'];

type Werte = {
  name: string;
  anbieter: string;
  notiz: string;
  vertragsbeginn: string;
  betrag: string;
  zahlungsintervall: Zahlungsintervall;
  art: Art;
  laufzeitMonate: string;
  kuendigungsfrist: string;
  kuendigungsfristEinheit: Kuendigungsfrist['einheit'];
  verlaengerungsperiodeMonate: string;
};

function ausVertrag(v?: Vertrag): Werte {
  const modell = v?.laufzeitmodell;
  const automatisch = modell?.art === 'AUTOMATISCHE_VERLAENGERUNG' ? modell : undefined;
  return {
    name: v?.name ?? '',
    anbieter: v?.anbieter ?? '',
    notiz: v?.notiz ?? '',
    vertragsbeginn: v?.vertragsbeginn ?? heuteIso(),
    betrag: v ? v.betrag.toFixed(2) : '',
    zahlungsintervall: v?.zahlungsintervall ?? 'MONATLICH',
    art: modell?.art ?? 'JEDERZEIT_KUENDBAR',
    laufzeitMonate: modell && 'laufzeitMonate' in modell ? String(modell.laufzeitMonate) : '12',
    kuendigungsfrist: String(automatisch?.kuendigungsfrist.menge ?? 3),
    kuendigungsfristEinheit: automatisch?.kuendigungsfrist.einheit ?? 'MONATE',
    verlaengerungsperiodeMonate: String(automatisch?.verlaengerungsperiodeMonate ?? 12),
  };
}

/**
 * Leer oder unlesbar ergibt NaN; das wird als JSON null verschickt und vom Backend als fehlend gemeldet.
 * Schweizer schreiben Beträge auch mit Komma oder Apostroph: „1'068,50“ → 1068.5.
 */
const zahlLesen = (text: string) => {
  const bereinigt = text.replace(/['’\s]/g, '').replace(',', '.');
  return bereinigt === '' ? Number.NaN : Number(bereinigt);
};

function laufzeitmodell(w: Werte): Laufzeitmodell {
  switch (w.art) {
    case 'JEDERZEIT_KUENDBAR':
      return { art: 'JEDERZEIT_KUENDBAR' };
    case 'BEFRISTET':
      return { art: 'BEFRISTET', laufzeitMonate: zahlLesen(w.laufzeitMonate) };
    case 'AUTOMATISCHE_VERLAENGERUNG':
      return {
        art: 'AUTOMATISCHE_VERLAENGERUNG',
        laufzeitMonate: zahlLesen(w.laufzeitMonate),
        kuendigungsfrist: { menge: zahlLesen(w.kuendigungsfrist), einheit: w.kuendigungsfristEinheit },
        verlaengerungsperiodeMonate: zahlLesen(w.verlaengerungsperiodeMonate),
      };
  }
}

const zuEingabe = (w: Werte): VertragEingabe => ({
  name: w.name,
  anbieter: w.anbieter,
  notiz: w.notiz.trim() || null,
  vertragsbeginn: w.vertragsbeginn,
  betrag: zahlLesen(w.betrag),
  zahlungsintervall: w.zahlungsintervall,
  laufzeitmodell: laufzeitmodell(w),
});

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
  const artWaehlen = (art: Art) =>
    setWerte((w) => ({
      ...w,
      art,
      // Wer von „befristet“ wegwechselt, kann nicht mehr einmalig zahlen.
      zahlungsintervall: intervalle(art).includes(w.zahlungsintervall) ? w.zahlungsintervall : 'MONATLICH',
    }));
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

      <fieldset className="grid gap-2">
        <legend className="mb-2 text-sm font-medium">Laufzeitmodell</legend>
        <div className="grid gap-2 sm:grid-cols-3">
          {LAUFZEITMODELLE.map((m) => (
            <label
              key={m.art}
              className={cn(
                'cursor-pointer rounded-lg border border-input bg-card px-3.5 py-3 text-sm transition has-[:focus-visible]:ring-[3px] has-[:focus-visible]:ring-ring/30',
                werte.art === m.art && 'border-primary ring-1 ring-primary',
              )}
            >
              <input type="radio" name="laufzeitmodell" value={m.art} checked={werte.art === m.art} onChange={() => artWaehlen(m.art)} className="sr-only" />
              <span className="block font-medium">{m.titel}</span>
              <span className="block text-[13px] text-muted-foreground">{m.text}</span>
            </label>
          ))}
        </div>
        <Meldung text={fehler['laufzeitmodell.art']} />
      </fieldset>

      {werte.art !== 'JEDERZEIT_KUENDBAR' && (
        <div className="grid gap-6 sm:grid-cols-2">
          <Feld id="laufzeitMonate" label="Laufzeit in Monaten" fehler={fehler['laufzeitmodell.laufzeitMonate']}>
            <Input id="laufzeitMonate" inputMode="numeric" value={werte.laufzeitMonate} onChange={setzen('laufzeitMonate')} aria-invalid={!!fehler['laufzeitmodell.laufzeitMonate']} className="tabular" />
          </Feld>
          {werte.art === 'AUTOMATISCHE_VERLAENGERUNG' && (
            <Feld id="verlaengerungsperiodeMonate" label="Verlängerungsperiode in Monaten" fehler={fehler['laufzeitmodell.verlaengerungsperiodeMonate']}>
              <Input
                id="verlaengerungsperiodeMonate"
                inputMode="numeric"
                value={werte.verlaengerungsperiodeMonate}
                onChange={setzen('verlaengerungsperiodeMonate')}
                aria-invalid={!!fehler['laufzeitmodell.verlaengerungsperiodeMonate']}
                className="tabular"
              />
            </Feld>
          )}
        </div>
      )}

      {werte.art === 'AUTOMATISCHE_VERLAENGERUNG' && (
        <Feld
          id="kuendigungsfrist"
          label="Kündigungsfrist"
          fehler={fehler['laufzeitmodell.kuendigungsfrist'] ?? fehler['laufzeitmodell.kuendigungsfrist.menge'] ?? fehler['laufzeitmodell.kuendigungsfrist.einheit']}
        >
          <div className="grid grid-cols-[1fr_1.4fr] gap-3">
            <Input id="kuendigungsfrist" inputMode="numeric" value={werte.kuendigungsfrist} onChange={setzen('kuendigungsfrist')} aria-invalid={!!fehler['laufzeitmodell.kuendigungsfrist.menge']} className="tabular" />
            <NativeSelect aria-label="Einheit der Kündigungsfrist" value={werte.kuendigungsfristEinheit} onChange={setzen('kuendigungsfristEinheit')}>
              <option value="MONATE">Monate</option>
              <option value="WOCHEN">Wochen</option>
            </NativeSelect>
          </div>
        </Feld>
      )}

      <div className="grid gap-6 sm:grid-cols-2">
        <Feld id="betrag" label="Betrag in CHF" fehler={fehler.betrag}>
          <Input id="betrag" inputMode="decimal" value={werte.betrag} onChange={setzen('betrag')} aria-invalid={!!fehler.betrag} placeholder="0.00" className="tabular" />
        </Feld>
        <Feld id="zahlungsintervall" label="Zahlungsintervall" fehler={fehler.zahlungsintervall}>
          <NativeSelect id="zahlungsintervall" value={werte.zahlungsintervall} onChange={setzen('zahlungsintervall')} aria-invalid={!!fehler.zahlungsintervall}>
            {intervalle(werte.art).map((i) => (
              <option key={i} value={i}>
                {ZAHLUNGSINTERVALL[i]}
              </option>
            ))}
          </NativeSelect>
        </Feld>
      </div>

      <Feld id="vertragsbeginn" label="Vertragsbeginn" fehler={fehler.vertragsbeginn}>
        <Input id="vertragsbeginn" type="date" value={werte.vertragsbeginn} onChange={setzen('vertragsbeginn')} aria-invalid={!!fehler.vertragsbeginn} />
      </Feld>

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
      <Meldung text={fehler} />
    </div>
  );
}

const Meldung = ({ text }: { text?: string }) => (text ? <p className="text-sm text-destructive">{text}</p> : null);
