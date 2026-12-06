import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate } from '@tanstack/react-router';
import { Eingabefehler, einstellungenAbfrage, vertragSpeichern } from '@/api/abfragen';
import type { Benachrichtigungskanalart, Einstellungen, Kuendigungsfrist, Laufzeitmodell, Vertrag, VertragEingabe, Waehrung, Zahlungsintervall } from '@/api/client';
import { startseitenSuche, type Wahl } from '@/lib/ausschnitt';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Feld, Meldung } from '@/components/Feld';
import { NativeSelect } from '@/components/ui/native-select';
import { Textarea } from '@/components/ui/textarea';
import { heuteIso, WAEHRUNGEN, ZAHLUNGSINTERVALL } from '@/lib/format';
import { cn } from '@/lib/utils';

type Art = Laufzeitmodell['art'];

/** Die eigene Auswahl an Benachrichtigungskanälen, oder der Standard aus den Einstellungen. */
type Benachrichtigungswahl = 'STANDARD' | 'EMAIL' | 'PUSH' | 'BEIDE';

const BENACHRICHTIGUNGSWAHL: { wahl: Benachrichtigungswahl; titel: string; benachrichtigungskanaele: Benachrichtigungskanalart[] | null }[] = [
  { wahl: 'STANDARD', titel: 'Standard', benachrichtigungskanaele: null },
  { wahl: 'EMAIL', titel: 'Nur E-Mail', benachrichtigungskanaele: ['EMAIL'] },
  { wahl: 'PUSH', titel: 'Nur Push', benachrichtigungskanaele: ['PUSH'] },
  { wahl: 'BEIDE', titel: 'E-Mail und Push', benachrichtigungskanaele: ['EMAIL', 'PUSH'] },
];

/** Die Wahl, die zur gespeicherten Auswahl passt; das Backend liefert sie sortiert. */
const wahlAus = (auswahl: Benachrichtigungskanalart[] | null | undefined): Benachrichtigungswahl =>
  BENACHRICHTIGUNGSWAHL.find((b) => (b.benachrichtigungskanaele ?? []).join() === (auswahl ?? []).join())?.wahl ?? 'STANDARD';

const BENACHRICHTIGUNGSKANALNAME: Record<Benachrichtigungskanalart, string> = { EMAIL: 'E-Mail', PUSH: 'Push' };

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
  waehrung: Waehrung;
  zahlungsintervall: Zahlungsintervall;
  art: Art;
  laufzeitMonate: string;
  kuendigungsfrist: string;
  kuendigungsfristEinheit: Kuendigungsfrist['einheit'];
  verlaengerungsperiodeMonate: string;
  benachrichtigung: Benachrichtigungswahl;
  vertragsnummer: string;
  kuendigungsadressePost: string;
  kuendigungsadresseEmail: string;
};

function ausVertrag(v: Vertrag | undefined, zeitzone: string | undefined): Werte {
  const modell = v?.laufzeitmodell;
  const automatisch = modell?.art === 'AUTOMATISCHE_VERLAENGERUNG' ? modell : undefined;
  return {
    name: v?.name ?? '',
    anbieter: v?.anbieter ?? '',
    notiz: v?.notiz ?? '',
    vertragsbeginn: v?.vertragsbeginn ?? heuteIso(zeitzone),
    betrag: v ? v.betrag.toFixed(2) : '',
    waehrung: v?.waehrung ?? 'CHF',
    zahlungsintervall: v?.zahlungsintervall ?? 'MONATLICH',
    art: modell?.art ?? 'JEDERZEIT_KUENDBAR',
    laufzeitMonate: modell && 'laufzeitMonate' in modell ? String(modell.laufzeitMonate) : '12',
    kuendigungsfrist: String(automatisch?.kuendigungsfrist.menge ?? 3),
    kuendigungsfristEinheit: automatisch?.kuendigungsfrist.einheit ?? 'MONATE',
    verlaengerungsperiodeMonate: String(automatisch?.verlaengerungsperiodeMonate ?? 12),
    benachrichtigung: wahlAus(v?.benachrichtigungskanaele),
    vertragsnummer: v?.vertragsnummer ?? '',
    kuendigungsadressePost: v?.kuendigungsadresse?.post ?? '',
    kuendigungsadresseEmail: v?.kuendigungsadresse?.email ?? '',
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
  waehrung: w.waehrung,
  zahlungsintervall: w.zahlungsintervall,
  laufzeitmodell: laufzeitmodell(w),
  benachrichtigungskanaele: BENACHRICHTIGUNGSWAHL.find((b) => b.wahl === w.benachrichtigung)!.benachrichtigungskanaele,
  vertragsnummer: w.vertragsnummer.trim() || null,
  // Beide leer heisst: keine Kündigungsadresse erfasst.
  kuendigungsadresse:
    w.kuendigungsadressePost.trim() || w.kuendigungsadresseEmail.trim()
      ? { post: w.kuendigungsadressePost.trim() || null, email: w.kuendigungsadresseEmail.trim() || null }
      : null,
});

/** [zurueck]: die Wahl des Zeitstrahls, von dem man kam; Speichern und Abbrechen führen dorthin zurück. */
export function VertragFormular({ vertrag, zurueck }: { vertrag?: Vertrag; zurueck?: Wahl }) {
  const einstellungen = useQuery(einstellungenAbfrage).data;
  const zeitzone = einstellungen?.zeitzone;
  const standard = einstellungen?.benachrichtigung.standardBenachrichtigungskanaele.map((k) => BENACHRICHTIGUNGSKANALNAME[k]).join(' und ');
  const [werte, setWerte] = useState(() => ausVertrag(vertrag, zeitzone));
  const queryClient = useQueryClient();
  const navigate = useNavigate();

  const speichern = useMutation({
    mutationFn: (eingabe: VertragEingabe) => vertragSpeichern(vertrag?.id, eingabe),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: ['vertraege'] });
      await navigate({ to: '/', search: startseitenSuche(zurueck) });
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
      <Feld id="anbieter" label="Anbieter (URL)" fehler={fehler.anbieter}>
        <Input
          id="anbieter"
          value={werte.anbieter}
          onChange={setzen('anbieter')}
          inputMode="url"
          autoComplete="off"
          autoCapitalize="none"
          spellCheck={false}
          aria-invalid={!!fehler.anbieter}
          placeholder="z. B. netflix.com"
        />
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
        <Feld id="betrag" label="Betrag" fehler={fehler.betrag ?? fehler.waehrung}>
          <div className="flex gap-2">
            <NativeSelect
              aria-label="Währung"
              value={werte.waehrung}
              onChange={setzen('waehrung')}
              aria-invalid={!!fehler.waehrung}
              className="w-[6.75rem] shrink-0"
            >
              {WAEHRUNGEN.map((w) => (
                <option key={w} value={w}>
                  {w}
                </option>
              ))}
            </NativeSelect>
            <Input id="betrag" inputMode="decimal" value={werte.betrag} onChange={setzen('betrag')} aria-invalid={!!fehler.betrag} placeholder="0.00" className="tabular" />
          </div>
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

      {werte.art !== 'JEDERZEIT_KUENDBAR' && (
        <fieldset className="grid gap-2">
          <legend className="mb-2 text-sm font-medium">Benachrichtigungen</legend>
          <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
            {BENACHRICHTIGUNGSWAHL.map((b) => (
              <label
                key={b.wahl}
                className={cn(
                  'cursor-pointer rounded-lg border border-input bg-card px-3.5 py-3 text-sm transition has-[:focus-visible]:ring-[3px] has-[:focus-visible]:ring-ring/30',
                  werte.benachrichtigung === b.wahl && 'border-primary ring-1 ring-primary',
                )}
              >
                <input
                  type="radio"
                  name="benachrichtigung"
                  value={b.wahl}
                  checked={werte.benachrichtigung === b.wahl}
                  onChange={() => setWerte((w) => ({ ...w, benachrichtigung: b.wahl }))}
                  className="sr-only"
                />
                <span className="block font-medium">{b.titel}</span>
                {b.wahl === 'STANDARD' && standard && <span className="block text-[13px] text-muted-foreground">{standard}</span>}
              </label>
            ))}
          </div>
          <Meldung text={fehler.benachrichtigungskanaele} />
          <OhneEmpfaenger
            gewaehlt={BENACHRICHTIGUNGSWAHL.find((b) => b.wahl === werte.benachrichtigung)!.benachrichtigungskanaele ?? einstellungen?.benachrichtigung.standardBenachrichtigungskanaele ?? []}
            empfaenger={einstellungen?.benachrichtigung.empfaenger}
          />
        </fieldset>
      )}

      <fieldset className="grid gap-6">
        <legend className="mb-2 text-sm font-medium">
          Für das Kündigungsschreiben <span className="font-normal text-muted-foreground">· optional</span>
        </legend>
        <Feld id="vertragsnummer" label="Vertragsnummer" hinweis="Kunden-, Policen- oder Mitgliedsnummer beim Anbieter" fehler={fehler.vertragsnummer}>
          <Input id="vertragsnummer" autoComplete="off" value={werte.vertragsnummer} onChange={setzen('vertragsnummer')} />
        </Feld>
        <div className="grid gap-6 sm:grid-cols-2">
          <Feld id="kuendigungsadressePost" label="Kündigungsadresse" fehler={fehler['kuendigungsadresse.post']}>
            <Textarea
              id="kuendigungsadressePost"
              rows={4}
              value={werte.kuendigungsadressePost}
              onChange={setzen('kuendigungsadressePost')}
              placeholder={'Firma\nStrasse Nr.\nPLZ Ort'}
            />
          </Feld>
          <Feld id="kuendigungsadresseEmail" label="Kündigung per E-Mail an" fehler={fehler['kuendigungsadresse.email']}>
            <Input
              id="kuendigungsadresseEmail"
              type="email"
              autoComplete="off"
              value={werte.kuendigungsadresseEmail}
              onChange={setzen('kuendigungsadresseEmail')}
              aria-invalid={!!fehler['kuendigungsadresse.email']}
            />
          </Feld>
        </div>
      </fieldset>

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
        <Button type="button" variant="ghost" onClick={() => navigate({ to: '/', search: startseitenSuche(zurueck) })}>
          Abbrechen
        </Button>
      </div>
    </form>
  );
}

/** Warnt, wenn für einen gewählten Benachrichtigungskanal kein Empfänger eingestellt ist: Darüber ginge sonst still nichts hinaus. */
function OhneEmpfaenger({ gewaehlt, empfaenger }: { gewaehlt: Benachrichtigungskanalart[]; empfaenger?: Einstellungen['benachrichtigung']['empfaenger'] }) {
  if (!empfaenger) return null;
  const fehlend = gewaehlt.filter((k) => (k === 'EMAIL' ? !empfaenger.email : !empfaenger.ntfyTopic));
  if (fehlend.length === 0) return null;
  const was = fehlend.map((k) => (k === 'EMAIL' ? 'keine E-Mail-Adresse' : 'kein ntfy-Topic')).join(' und ');
  return (
    <p className="text-[13px] text-muted-foreground">
      In den{' '}
      <Link to="/einstellungen" className="underline underline-offset-2 hover:text-foreground">
        Einstellungen
      </Link>{' '}
      ist noch {was} gespeichert. Bis dahin geht darüber nichts hinaus.
    </p>
  );
}
