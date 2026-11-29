import type { ComponentProps } from 'react';
import { cn } from '@/lib/utils';

export const feldKlassen =
  'w-full min-w-0 rounded-lg border border-input bg-card px-3.5 py-2.5 text-base shadow-xs outline-none transition placeholder:text-muted-foreground focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/30 aria-invalid:border-destructive aria-invalid:ring-destructive/20 sm:text-sm';

export function Input({ className, ...props }: ComponentProps<'input'>) {
  return <input data-slot="input" className={cn(feldKlassen, 'h-11', className)} {...props} />;
}
