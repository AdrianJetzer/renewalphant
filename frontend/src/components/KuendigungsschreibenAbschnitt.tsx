import { useEffect, useRef, useState } from 'react';
import { useMutation } from '@tanstack/react-query';
import { Link } from '@tanstack/react-router';
import { AnimatePresence, motion } from 'motion/react';
import { AbsenderdatenFehlen, kuendigungsschreibenPdf, kuendigungsschreibenText } from '@/api/abfragen';
import type { Vertrag } from '@/api/client';
import { Button } from '@/components/ui/button';
import { sanft } from '@/lib/bewegung';

/**
 * Erzeugt das Kündigungsschreiben: Vorschau als Text, PDF herunterladen, Text kopieren,
 * danach der Vorschlag, die Kündigung gleich zu erfassen.
 */
export function KuendigungsschreibenAbschnitt({
  vertrag,
  sofortErzeugen,
  kuendigungErfassen,
}: {
  vertrag: Vertrag;
  /** Aus der Kopfkarte kommend: gleich erzeugen und hinscrollen. */
  sofortErzeugen: boolean;
  kuendigungErfassen: () => void;
}) {
  const rahmen = useRef<HTMLElement>(null);
  const vorschau = useRef<HTMLPreElement>(null);
  const [kopiert, setKopiert] = useState(false);
  const [kopierenVerweigert, setKopierenVerweigert] = useState(false);
  const [heruntergeladen, setHeruntergeladen] = useState(false);
  const text = useMutation({ mutationFn: () => kuendigungsschreibenText(vertrag.id) });
  const pdf = useMutation({
    mutationFn: () => kuendigungsschreibenPdf(vertrag.id),
    onSuccess: ({ pdf, dateiname }) => {
      herunterladen(pdf, dateiname);
      setHeruntergeladen(true);
    },
  });

  useEffect(() => {
    if (!sofortErzeugen) return;
    rahmen.current?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    text.mutate();
    // Nur beim Ankommen aus der Kopfkarte.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [sofortErzeugen]);

  const kopieren = async () => {
    if (!text.data) return;
    try {
      await navigator.clipboard.writeText(text.data);
      setKopiert(true);
    } catch {
      // Der Browser lässt nicht in die Zwischenablage schreiben: Text markieren, damit er sich von Hand kopieren lässt.
      const auswahl = window.getSelection();
      if (vorschau.current && auswahl) {
        auswahl.selectAllChildren(vorschau.current);
      }
      setKopierenVerweigert(true);
    }
  };
  const fehler = text.error ?? pdf.error;
  // Erst nach PDF oder Kopie fragen, ob die Kündigung gleich erfasst werden soll; vorher wäre es zu früh.
  const vorschlagen = (kopiert || kopierenVerweigert || heruntergeladen) && vertrag.status === 'AKTIV';

  return (
    <section ref={rahmen} className="mb-10 scroll-mt-6 rounded-2xl border border-border bg-card/50 p-4">
      {!text.data && (
        <div className="flex flex-wrap items-center gap-3">
          <Button variant="outline" size="sm" disabled={text.isPending} onClick={() => text.mutate()}>
            {text.isPending ? 'Wird erzeugt …' : 'Kündigungsschreiben erzeugen'}
          </Button>
          {!fehler && <span className="text-[13px] text-muted-foreground">als PDF oder Text, mit deinen Absenderdaten</span>}
        </div>
      )}

      {fehler && (
        <p role="alert" className="mt-3 text-sm text-destructive">
          {fehler.message}{' '}
          {fehler instanceof AbsenderdatenFehlen && (
            <Link to="/einstellungen" className="underline underline-offset-2">
              Zu den Einstellungen
            </Link>
          )}
        </p>
      )}

      {text.data && (
        <>
          <div className="mb-3 flex items-baseline justify-between gap-3">
            <h2 className="font-medium">Kündigungsschreiben</h2>
            <button type="button" onClick={() => text.reset()} className="text-[13px] text-muted-foreground hover:text-foreground">
              Schliessen
            </button>
          </div>
          <pre ref={vorschau} className="max-h-80 overflow-auto whitespace-pre-wrap rounded-lg border border-border bg-background p-4 font-sans text-[13px] leading-relaxed">
            {text.data}
          </pre>
          <div className="mt-3 flex flex-wrap items-center gap-3">
            <Button size="sm" disabled={pdf.isPending} onClick={() => pdf.mutate()}>
              {pdf.isPending ? 'Wird erzeugt …' : 'PDF herunterladen'}
            </Button>
            <Button size="sm" variant="outline" onClick={kopieren}>
              {kopiert ? 'Kopiert' : 'Text kopieren'}
            </Button>
            {kopierenVerweigert && !kopiert && (
              <span role="status" className="text-[13px] text-muted-foreground">
                Der Browser erlaubt kein Kopieren. Der Text ist markiert: mit ⌘C bzw. Ctrl+C kopieren.
              </span>
            )}
          </div>
          <AnimatePresence>
            {vorschlagen && (
              <motion.div
                initial={{ opacity: 0, y: 6 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0 }}
                transition={{ duration: 0.4, ease: sanft }}
                className="mt-4 flex flex-wrap items-center gap-3 border-t border-border pt-4"
              >
                <span className="text-sm">Kündigung jetzt erfassen?</span>
                <Button size="sm" variant="outline" onClick={kuendigungErfassen}>
                  Ja, erfassen
                </Button>
              </motion.div>
            )}
          </AnimatePresence>
        </>
      )}
    </section>
  );
}

function herunterladen(blob: Blob, dateiname: string) {
  const url = URL.createObjectURL(blob);
  const a = Object.assign(document.createElement('a'), { href: url, download: dateiname });
  document.body.append(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}
