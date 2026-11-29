import { wochentagLang } from '@/lib/format';

export function Kopf({ heute }: { heute: Date }) {
  return (
    <header className="flex items-center justify-between py-6 text-sm">
      <span className="font-serif text-[26px] leading-none tracking-tight">
        Wächter<span className="text-primary">.</span>
      </span>
      <span className="text-muted-foreground">{wochentagLang(heute)}</span>
    </header>
  );
}
