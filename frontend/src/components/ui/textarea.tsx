import type { ComponentProps } from 'react';
import { cn } from '@/lib/utils';
import { feldKlassen } from './input';

export function Textarea({ className, ...props }: ComponentProps<'textarea'>) {
  return <textarea data-slot="textarea" className={cn(feldKlassen, 'min-h-20 resize-y', className)} {...props} />;
}
