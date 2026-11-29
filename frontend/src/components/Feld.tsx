import type { ReactNode } from 'react';
import { Label } from '@/components/ui/label';

/** Ein Formularfeld mit Beschriftung und der Meldung des Backends darunter. */
export function Feld({ id, label, optional, hinweis, fehler, children }: { id: string; label: string; optional?: boolean; hinweis?: string; fehler?: string; children: ReactNode }) {
  return (
    <div className="grid gap-2">
      <Label htmlFor={id}>
        {label}
        {optional && <span className="font-normal text-muted-foreground"> · optional</span>}
      </Label>
      {children}
      {hinweis && !fehler && <p className="text-[13px] text-muted-foreground">{hinweis}</p>}
      <Meldung text={fehler} />
    </div>
  );
}

export const Meldung = ({ text }: { text?: string }) => (text ? <p className="text-sm text-destructive">{text}</p> : null);
