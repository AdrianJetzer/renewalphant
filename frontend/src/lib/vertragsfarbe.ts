/**
 * Kräftige, gut unterscheidbare Farben, die auf Papier und im Dunkeln weisse Schrift tragen.
 * Violett fehlt bewusst: Es ist die Akzentfarbe und markiert Dringendes.
 */
const FARBEN = [
  '#E11D48', '#F97316', '#D97706', '#65A30D', '#059669',
  '#0891B2', '#2563EB', '#C026D3', '#DB2777', '#475569',
];

/** Die Farbe eines Vertrags, deterministisch aus seiner ID abgeleitet (nicht gespeichert). */
export function vertragsfarbe(id: string): string {
  // FNV-1a: kleine, stabile Streuung über die Zeichen der ID.
  let hash = 0x811c9dc5;
  for (let i = 0; i < id.length; i++) {
    hash ^= id.charCodeAt(i);
    hash = Math.imul(hash, 0x01000193);
  }
  return FARBEN[(hash >>> 0) % FARBEN.length]!;
}
