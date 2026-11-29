import { useEffect, useRef, useState, type ReactNode } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link } from '@tanstack/react-router';
import { einstellungenAbfrage, vertragAbfrage } from '@/api/abfragen';
import { Kopf } from '@/components/Kopf';
import { KuendigungAbschnitt } from '@/components/KuendigungAbschnitt';
import { KuendigungsschreibenAbschnitt } from '@/components/KuendigungsschreibenAbschnitt';
import { VertragFormular } from '@/components/VertragFormular';

function Rahmen({ titel, children }: { titel: ReactNode; children: ReactNode }) {
  return (
    <div className="mx-auto min-h-screen max-w-xl px-5 pb-24 sm:px-8">
      <Kopf heute={new Date()} />
      <Link to="/" className="text-sm text-muted-foreground hover:text-foreground">
        ← Übersicht
      </Link>
      <h1 className="mt-6 mb-8 font-serif text-[40px] leading-none sm:text-[48px]">{titel}</h1>
      {children}
    </div>
  );
}

export function VertragNeu() {
  // Der vorgeschlagene Vertragsbeginn ist „heute“ in der Zeitzone aus den Einstellungen, darum erst danach anzeigen.
  const einstellungen = useQuery(einstellungenAbfrage);
  return (
    <Rahmen titel="Vertrag erfassen">
      {(einstellungen.data || einstellungen.isError) && <VertragFormular />}
    </Rahmen>
  );
}

export function VertragBearbeiten({ id, schreiben, kuendigen }: { id: string; schreiben: boolean; kuendigen: boolean }) {
  const vertrag = useQuery(vertragAbfrage(id));
  const [kuendigungOffen, setKuendigungOffen] = useState(kuendigen);
  const kuendigung = useRef<HTMLDivElement>(null);
  // Aus der Kopfkarte mit ?kuendigen: gleich zum offenen Formular.
  useEffect(() => {
    if (kuendigen && vertrag.data) kuendigung.current?.scrollIntoView({ behavior: 'smooth', block: 'center' });
  }, [kuendigen, vertrag.data?.id]);
  return (
    <Rahmen titel={vertrag.data ? <em className="italic">{vertrag.data.name}</em> : 'Vertrag'}>
      {vertrag.isError && <p className="text-muted-foreground">{vertrag.error.message}</p>}
      {vertrag.data && (
        <>
          {vertrag.data.status !== 'BEENDET' && (
            <KuendigungsschreibenAbschnitt
              vertrag={vertrag.data}
              sofortErzeugen={schreiben}
              kuendigungErfassen={() => {
                setKuendigungOffen(true);
                kuendigung.current?.scrollIntoView({ behavior: 'smooth', block: 'center' });
              }}
            />
          )}
          <div ref={kuendigung}>
            <KuendigungAbschnitt key={`${vertrag.data.id}-${vertrag.data.status}`} vertrag={vertrag.data} offen={kuendigungOffen} setOffen={setKuendigungOffen} />
          </div>
          <VertragFormular key={vertrag.data.id} vertrag={vertrag.data} />
        </>
      )}
    </Rahmen>
  );
}
