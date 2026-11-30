/**
 * Ob der Anbieter eine Webseite ist, die sich öffnen lässt: eine http- oder https-Adresse mit Host.
 * Verträge von vor dieser Regel können noch einen Namen enthalten; für sie gibt es keinen Link.
 */
export function istWebseite(anbieter: string): boolean {
  if (/\s/.test(anbieter)) return false;
  try {
    const url = new URL(anbieter);
    return (url.protocol === 'https:' || url.protocol === 'http:') && url.hostname.includes('.');
  } catch {
    return false;
  }
}
