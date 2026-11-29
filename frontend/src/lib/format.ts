const ZEITZONE = 'Europe/Zurich';

/** „Sonntag, 29. November“ */
export const wochentagLang = (d: Date) =>
  new Intl.DateTimeFormat('de-CH', { weekday: 'long', day: 'numeric', month: 'long', timeZone: ZEITZONE }).format(d);
