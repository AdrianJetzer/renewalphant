import { initialen } from '@/lib/format';
import { vertragsfarbe } from '@/lib/vertragsfarbe';

export function Monogramm({ id, name }: { id: string; name: string }) {
  return (
    <span
      aria-hidden
      className="grid size-10 shrink-0 place-items-center rounded-full text-[13px] font-semibold text-white shadow-[inset_0_-2px_0_rgba(0,0,0,0.15)]"
      style={{ background: vertragsfarbe(id) }}
    >
      {initialen(name)}
    </span>
  );
}
