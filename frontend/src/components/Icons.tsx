import type { ComponentProps } from 'react';

/** Strichsymbole im Stil der Schrift: 24er-Raster, 1.75 Strich, runde Enden. */
function Strichsymbol(props: ComponentProps<'svg'>) {
  return (
    <svg
      viewBox="0 0 24 24"
      width={18}
      height={18}
      fill="none"
      stroke="currentColor"
      strokeWidth={1.75}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden
      {...props}
    />
  );
}

/** Pfeil aus einem Kasten: öffnet etwas ausserhalb der App. */
export function WebseiteIcon() {
  return (
    <Strichsymbol>
      <path d="M14 4h6v6" />
      <path d="M20 4 11 13" />
      <path d="M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5" />
    </Strichsymbol>
  );
}

/** Stift: bearbeiten. */
export function BearbeitenIcon() {
  return (
    <Strichsymbol>
      <path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L8 18l-4 1 1-4Z" />
      <path d="m14.5 5.5 3 3" />
    </Strichsymbol>
  );
}
