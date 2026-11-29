import type { ReactNode } from 'react';

/** Kleines Abzeichen, z. B. „gekündigt · endet 13.01.2027“. */
export function Abzeichen({ children }: { children: ReactNode }) {
  return (
    <span className="inline-block rounded-full bg-foreground/[0.07] px-2 py-0.5 text-[11px] font-medium text-foreground whitespace-nowrap">
      {children}
    </span>
  );
}
