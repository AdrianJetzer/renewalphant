import { useEffect, useState, type FormEvent, type ReactNode } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from '@tanstack/react-router';
import { AnimatePresence, motion } from 'motion/react';
import { Eingabefehler, einstellungenAbfrage, einstellungenSpeichern, testBenachrichtigungSenden } from '@/api/abfragen';
import type { Benachrichtigungskanalart, Einstellungen, EinstellungenEingabe } from '@/api/client';
import { Feld, Meldung } from '@/components/Feld';
import { Kopf } from '@/components/Kopf';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { NativeSelect } from '@/components/ui/native-select';
import { Textarea } from '@/components/ui/textarea';
import { sanft } from '@/lib/bewegung';
import { datum } from '@/lib/format';
import { cn } from '@/lib/utils';

const BENACHRICHTIGUNGSKANAELE: { kanal: Benachrichtigungskanalart; titel: string; text: string }[] = [
  { kanal: 'EMAIL', titel: 'E-Mail', text: 'an die Adresse unten' },
  { kanal: 'PUSH', titel: 'Push', text: 'über ntfy aufs Handy' },
];

/** Was im Formular steht: Vorlaufzeiten als Text („30, 7“), leere Felder als leerer Text. */
type Werte = {
  zeitzone: string;
  versandzeit: string;
  kuendigungserinnerung: string;
  ablaufbenachrichtigung: string;
  standardBenachrichtigungskanaele: Benachrichtigungskanalart[];
  email: string;
  ntfyTopic: string;
  name: string;
  anschrift: string;
  eurChf: string;
  usdChf: string;
};

const ausEinstellungen = (e: Einstellungen): Werte => ({
  zeitzone: e.zeitzone,
  versandzeit: e.versandzeit,
  kuendigungserinnerung: e.vorlaufzeiten.kuendigungserinnerung.join(', '),
  ablaufbenachrichtigung: e.vorlaufzeiten.ablaufbenachrichtigung.join(', '),
  standardBenachrichtigungskanaele: e.benachrichtigung.standardBenachrichtigungskanaele,
  email: e.benachrichtigung.empfaenger.email ?? '',
  ntfyTopic: e.benachrichtigung.empfaenger.ntfyTopic ?? '',
  name: e.absenderdaten.name ?? '',
  anschrift: e.absenderdaten.anschrift ?? '',
  eurChf: String(e.umrechnungskurse.eurChf),
  usdChf: String(e.umrechnungskurse.usdChf),
});

/** „0,93“ oder „0.93“ → 0.93. Was keine Zahl ist, bleibt NaN und wird vor dem Senden gemeldet. */
const kursLesen = (text: string) => {
  const t = text.trim().replace(',', '.');
  return /^\d+(\.\d+)?$/.test(t) ? Number(t) : NaN;
};

/** „30, 7“ → [30, 7]. Was keine ganze Zahl ist, bleibt NaN und wird vor dem Senden gemeldet. */
const tageLesen = (text: string) => text.split(/[\s,;]+/).filter(Boolean).map((t) => (/^\d+$/.test(t) ? Number(t) : NaN));

const leerAlsNull = (text: string) => (text.trim() ? text : null);

const zuEinstellungen = (w: Werte): EinstellungenEingabe => ({
  zeitzone: w.zeitzone,
  versandzeit: w.versandzeit,
  vorlaufzeiten: { kuendigungserinnerung: tageLesen(w.kuendigungserinnerung), ablaufbenachrichtigung: tageLesen(w.ablaufbenachrichtigung) },
  benachrichtigung: {
    standardBenachrichtigungskanaele: w.standardBenachrichtigungskanaele,
    empfaenger: { email: leerAlsNull(w.email), ntfyTopic: leerAlsNull(w.ntfyTopic) },
  },
  absenderdaten: { name: leerAlsNull(w.name), anschrift: leerAlsNull(w.anschrift) },
  umrechnungskurse: { eurChf: kursLesen(w.eurChf), usdChf: kursLesen(w.usdChf) },
});

/** Alle Zeitzonen, die der Browser kennt; die gespeicherte steht sicher dabei. */
function zeitzonen(aktuell: string) {
  const alle = Intl.supportedValuesOf('timeZone');
  return alle.includes(aktuell) ? alle : [aktuell, ...alle];
}

export function EinstellungenSeite() {
  const einstellungen = useQuery(einstellungenAbfrage);
  return (
    <div className="mx-auto min-h-screen max-w-xl px-5 pb-24 sm:px-8">
      <Kopf heute={new Date()} />
      <Link to="/" className="text-sm text-muted-foreground hover:text-foreground">
        ← Übersicht
      </Link>
      <h1 className="mt-6 mb-2 font-serif text-[40px] leading-none sm:text-[48px]">Einstellungen</h1>
      <p className="mb-10 text-[15px] text-muted-foreground">Gelten für alle Verträge.</p>
      {einstellungen.isError && <p className="text-muted-foreground">{einstellungen.error.message}</p>}
      {/* Erst mit den geladenen Werten anzeigen, damit nichts Leeres gespeichert werden kann. */}
      {einstellungen.data && <Formular gespeichert={einstellungen.data} />}
    </div>
  );
}

function Formular({ gespeichert }: { gespeichert: Einstellungen }) {
  const queryClient = useQueryClient();
  const [werte, setWerte] = useState(() => ausEinstellungen(gespeichert));
  const [bestaetigt, setBestaetigt] = useState(false);
  const [tageFehler, setTageFehler] = useState<Record<string, string>>({});

  const speichern = useMutation({
    mutationFn: einstellungenSpeichern,
    onSuccess: async (neu) => {
      queryClient.setQueryData(einstellungenAbfrage.queryKey, neu);
      setWerte(ausEinstellungen(neu));
      setBestaetigt(true);
      // Zeitzone und Vorlaufzeiten ändern „heute“ und was dringend ist.
      await queryClient.invalidateQueries({ queryKey: ['vertraege'] });
    },
  });
  useEffect(() => {
    if (!bestaetigt) return;
    const zeit = setTimeout(() => setBestaetigt(false), 3000);
    return () => clearTimeout(zeit);
  }, [bestaetigt]);

  const fehler = { ...(speichern.error instanceof Eingabefehler ? speichern.error.fehler : {}), ...tageFehler };
  const setzen = (feld: keyof Werte) => (e: { target: { value: string } }) => {
    setBestaetigt(false);
    setWerte((w) => ({ ...w, [feld]: e.target.value }));
  };
  const gewaehlt = (kanal: Benachrichtigungskanalart) => werte.standardBenachrichtigungskanaele.includes(kanal);
  const umschalten = (kanal: Benachrichtigungskanalart) =>
    setWerte((w) => ({
      ...w,
      standardBenachrichtigungskanaele: gewaehlt(kanal)
        ? w.standardBenachrichtigungskanaele.filter((k) => k !== kanal)
        : [...w.standardBenachrichtigungskanaele, kanal],
    }));

  const absenden = (e: FormEvent) => {
    e.preventDefault();
    const eingabe = zuEinstellungen(werte);
    const unlesbar: Record<string, string> = {};
    for (const art of ['kuendigungserinnerung', 'ablaufbenachrichtigung'] as const) {
      if (eingabe.vorlaufzeiten[art].some(Number.isNaN)) unlesbar[`vorlaufzeiten.${art}`] = 'Bitte ganze Tage, durch Komma getrennt, z. B. 30, 7.';
    }
    for (const kurs of ['eurChf', 'usdChf'] as const) {
      if (Number.isNaN(eingabe.umrechnungskurse[kurs])) unlesbar[`umrechnungskurse.${kurs}`] = 'Bitte den Kurs als Zahl angeben, z. B. 0.93.';
    }
    setTageFehler(unlesbar);
    if (Object.keys(unlesbar).length === 0) speichern.mutate(eingabe);
  };

  return (
    <form onSubmit={absenden} noValidate className="grid gap-12">
      <Abschnitt titel="Benachrichtigungen" text="Wie und wann die App an Fristen erinnert.">
        <fieldset className="grid gap-2">
          <legend className="mb-2 text-sm font-medium">Standard-Benachrichtigungskanalart</legend>
          <div className="grid grid-cols-2 gap-2">
            {BENACHRICHTIGUNGSKANAELE.map((k) => (
              <label
                key={k.kanal}
                className={cn(
                  'cursor-pointer rounded-lg border border-input bg-card px-3.5 py-3 text-sm transition has-[:focus-visible]:ring-[3px] has-[:focus-visible]:ring-ring/30',
                  gewaehlt(k.kanal) && 'border-primary ring-1 ring-primary',
                )}
              >
                <input type="checkbox" checked={gewaehlt(k.kanal)} onChange={() => umschalten(k.kanal)} className="sr-only" />
                <span className="block font-medium">{k.titel}</span>
                <span className="block text-[13px] text-muted-foreground">{k.text}</span>
              </label>
            ))}
          </div>
          <Meldung text={fehler['benachrichtigung.standardBenachrichtigungskanaele']} />
        </fieldset>
        <Feld id="email" label="E-Mail-Adresse" optional={!gewaehlt('EMAIL')} fehler={fehler['benachrichtigung.empfaenger.email']}>
          <Input id="email" type="email" autoComplete="email" value={werte.email} onChange={setzen('email')} aria-invalid={!!fehler['benachrichtigung.empfaenger.email']} />
        </Feld>
        <TestBenachrichtigung
          art="EMAIL"
          gespeichert={gespeichert.benachrichtigung.empfaenger.email}
          geaendert={werte.email.trim() !== (gespeichert.benachrichtigung.empfaenger.email ?? '')}
        />
        <Feld
          id="ntfyTopic"
          label="ntfy-Topic"
          optional={!gewaehlt('PUSH')}
          hinweis="Das Topic, das du in der ntfy-App abonnierst."
          fehler={fehler['benachrichtigung.empfaenger.ntfyTopic']}
        >
          <Input id="ntfyTopic" autoComplete="off" spellCheck={false} value={werte.ntfyTopic} onChange={setzen('ntfyTopic')} aria-invalid={!!fehler['benachrichtigung.empfaenger.ntfyTopic']} />
        </Feld>
        <TestBenachrichtigung
          art="PUSH"
          gespeichert={gespeichert.benachrichtigung.empfaenger.ntfyTopic}
          geaendert={werte.ntfyTopic.trim() !== (gespeichert.benachrichtigung.empfaenger.ntfyTopic ?? '')}
        />
        <div className="grid gap-6 sm:grid-cols-2">
          <Feld
            id="kuendigungserinnerung"
            label="Kündigungserinnerung"
            hinweis="Tage vor dem Kündigungsstichtag"
            fehler={fehler['vorlaufzeiten.kuendigungserinnerung']}
          >
            <Input id="kuendigungserinnerung" inputMode="numeric" value={werte.kuendigungserinnerung} onChange={setzen('kuendigungserinnerung')} aria-invalid={!!fehler['vorlaufzeiten.kuendigungserinnerung']} className="tabular" />
          </Feld>
          <Feld
            id="ablaufbenachrichtigung"
            label="Ablaufbenachrichtigung"
            hinweis="Tage vor dem Laufzeitende"
            fehler={fehler['vorlaufzeiten.ablaufbenachrichtigung']}
          >
            <Input id="ablaufbenachrichtigung" inputMode="numeric" value={werte.ablaufbenachrichtigung} onChange={setzen('ablaufbenachrichtigung')} aria-invalid={!!fehler['vorlaufzeiten.ablaufbenachrichtigung']} className="tabular" />
          </Feld>
        </div>
      </Abschnitt>

      <Abschnitt titel="Absenderdaten" text="Stehen als Absender im Kündigungsschreiben.">
        <Feld id="name" label="Name" optional fehler={fehler['absenderdaten.name']}>
          <Input id="name" autoComplete="name" value={werte.name} onChange={setzen('name')} />
        </Feld>
        <Feld id="anschrift" label="Anschrift" optional fehler={fehler['absenderdaten.anschrift']}>
          <Textarea id="anschrift" autoComplete="street-address" rows={3} value={werte.anschrift} onChange={setzen('anschrift')} placeholder={'Strasse Nr.\nPLZ Ort'} />
        </Feld>
      </Abschnitt>

      <Abschnitt
        titel="Umrechnungskurse"
        text={`Rechnen EUR und USD für die Summen auf der Startseite in CHF um. Die App holt keine Kurse, du führst sie selbst nach. Stand ${datum(gespeichert.umrechnungskurse.stand)}.`}
      >
        <div className="grid gap-6 sm:grid-cols-2">
          <Feld id="eurChf" label="1 EUR in CHF" fehler={fehler['umrechnungskurse.eurChf']}>
            <Input id="eurChf" inputMode="decimal" value={werte.eurChf} onChange={setzen('eurChf')} aria-invalid={!!fehler['umrechnungskurse.eurChf']} className="tabular" />
          </Feld>
          <Feld id="usdChf" label="1 USD in CHF" fehler={fehler['umrechnungskurse.usdChf']}>
            <Input id="usdChf" inputMode="decimal" value={werte.usdChf} onChange={setzen('usdChf')} aria-invalid={!!fehler['umrechnungskurse.usdChf']} className="tabular" />
          </Feld>
        </div>
      </Abschnitt>

      <Abschnitt titel="Zeit" text="Bestimmt, welcher Tag heute ist und wann Benachrichtigungen verschickt werden.">
        <div className="grid gap-6 sm:grid-cols-[1.6fr_1fr]">
          <Feld id="zeitzone" label="Zeitzone" fehler={fehler.zeitzone}>
            <NativeSelect id="zeitzone" value={werte.zeitzone} onChange={setzen('zeitzone')} aria-invalid={!!fehler.zeitzone}>
              {zeitzonen(werte.zeitzone).map((z) => (
                <option key={z} value={z}>
                  {z.replaceAll('_', ' ')}
                </option>
              ))}
            </NativeSelect>
          </Feld>
          <Feld id="versandzeit" label="Versandzeit" fehler={fehler.versandzeit}>
            <Input id="versandzeit" type="time" value={werte.versandzeit} onChange={setzen('versandzeit')} aria-invalid={!!fehler.versandzeit} className="tabular" />
          </Feld>
        </div>
      </Abschnitt>

      <div className="flex flex-wrap items-center gap-4">
        <Button type="submit" disabled={speichern.isPending}>
          Speichern
        </Button>
        <AnimatePresence>
          {bestaetigt && (
            <motion.p
              role="status"
              initial={{ opacity: 0, x: -6 }}
              animate={{ opacity: 1, x: 0 }}
              exit={{ opacity: 0 }}
              transition={{ duration: 0.4, ease: sanft }}
              className="flex items-center gap-2 text-sm text-muted-foreground"
            >
              <span aria-hidden className="size-2 rounded-full bg-emerald-500" />
              Gespeichert
            </motion.p>
          )}
        </AnimatePresence>
        {speichern.isError && <p className="text-sm text-destructive">{speichern.error.message}</p>}
      </div>
    </form>
  );
}

const TEST: Record<Benachrichtigungskanalart, { knopf: string; empfaenger: string; verschickt: string }> = {
  EMAIL: { knopf: 'Test-E-Mail senden', empfaenger: 'eine E-Mail-Adresse', verschickt: 'Verschickt. Schau in dein Postfach.' },
  PUSH: { knopf: 'Test-Push senden', empfaenger: 'ein ntfy-Topic', verschickt: 'Verschickt. Schau auf dein Handy.' },
};

/** Prüft den Versand mit dem gespeicherten Empfänger, nicht mit dem gerade getippten. */
function TestBenachrichtigung({ art, gespeichert, geaendert }: { art: Benachrichtigungskanalart; gespeichert: string | null; geaendert: boolean }) {
  const senden = useMutation({ mutationFn: () => testBenachrichtigungSenden(art) });
  const t = TEST[art];
  const hinweis = !gespeichert
    ? `Erst ${t.empfaenger} speichern, dann lässt sich der Versand testen.`
    : geaendert
      ? `Geht an das Gespeicherte (${gespeichert}). Erst speichern, um das Neue zu testen.`
      : `Geht an ${gespeichert}.`;
  return (
    <div className="-mt-2 flex flex-wrap items-center gap-x-4 gap-y-2">
      <Button type="button" variant="outline" size="sm" disabled={!gespeichert || senden.isPending} onClick={() => senden.mutate()}>
        {senden.isPending ? 'Wird gesendet …' : t.knopf}
      </Button>
      <p role="status" className={cn('text-[13px]', senden.isError ? 'text-destructive' : 'text-muted-foreground')}>
        {senden.isError ? senden.error.message : senden.isSuccess ? t.verschickt : hinweis}
      </p>
    </div>
  );
}

function Abschnitt({ titel, text, children }: { titel: string; text: string; children: ReactNode }) {
  return (
    <section className="grid gap-6">
      <div className="border-b border-border pb-3">
        <h2 className="font-serif text-[30px] leading-none">{titel}</h2>
        <p className="mt-2 text-[13px] text-muted-foreground">{text}</p>
      </div>
      {children}
    </section>
  );
}
