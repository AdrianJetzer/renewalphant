import type { ComponentProps } from 'react';
import { cn } from '@/lib/utils';
import { feldKlassen } from './input';

const PFEIL =
  'bg-[url("data:image/svg+xml,%3Csvg%20xmlns%3D%22http%3A//www.w3.org/2000/svg%22%20viewBox%3D%220%200%2024%2024%22%20fill%3D%22none%22%20stroke%3D%22%2378716c%22%20stroke-width%3D%222%22%3E%3Cpath%20d%3D%22m6%209%206%206%206-6%22/%3E%3C/svg%3E")]';

/** Natives Auswahlfeld: am Handy mit der Auswahl des Systems. */
export function NativeSelect({ className, ...props }: ComponentProps<'select'>) {
  return (
    <select
      data-slot="native-select"
      className={cn(feldKlassen, 'h-11 appearance-none bg-[length:16px] bg-[right_0.875rem_center] bg-no-repeat pr-10', PFEIL, className)}
      {...props}
    />
  );
}
