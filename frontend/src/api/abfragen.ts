import { queryOptions } from '@tanstack/react-query';
import { api, type Benachrichtigungskanalart, type EinstellungenEingabe, type VertragEingabe } from './client';

/** Die laufenden Verträge (aktiv und gekündigt). */
export const vertraegeAbfrage = queryOptions({
  queryKey: ['vertraege', 'laufend'],
  queryFn: async () => {
    const { data, error } = await api.GET('/vertraege');
    if (error || !data) throw new Error('Verträge konnten nicht geladen werden.');
    return data;
  },
});

/** Das Archiv: die beendeten Verträge. */
export const archivAbfrage = queryOptions({
  queryKey: ['vertraege', 'archiv'],
  queryFn: async () => {
    const { data, error } = await api.GET('/vertraege', { params: { query: { status: ['BEENDET'] } } });
    if (error || !data) throw new Error('Das Archiv konnte nicht geladen werden.');
    return data;
  },
});

/** Was die Startseite braucht: Fristen, die nächsten Ereignisse jedes Vertrags und Kosten. Liegt unter „vertraege“, damit Änderungen sie mit auffrischen. */
export const uebersichtAbfrage = queryOptions({
  queryKey: ['vertraege', 'uebersicht'],
  queryFn: async () => {
    const { data, error } = await api.GET('/uebersicht');
    if (error || !data) throw new Error('Die Übersicht konnte nicht geladen werden.');
    return data;
  },
});

export const vertragAbfrage = (id: string) =>
  queryOptions({
    queryKey: ['vertraege', 'einzeln', id],
    queryFn: async () => {
      const { data, error } = await api.GET('/vertraege/{id}', { params: { path: { id } } });
      if (error || !data) throw new Error(error?.meldung ?? 'Der Vertrag konnte nicht geladen werden.');
      return data;
    },
  });

/** Das Backend hat die Eingabe abgelehnt, mit einer Meldung pro Feld. */
export class Eingabefehler extends Error {
  constructor(readonly fehler: Record<string, string>) {
    super('Bitte die markierten Angaben prüfen.');
  }
}

export async function vertragSpeichern(id: string | undefined, eingabe: VertragEingabe) {
  const { data, error, response } = id
    ? await api.PUT('/vertraege/{id}', { params: { path: { id } }, body: eingabe })
    : await api.POST('/vertraege', { body: eingabe });
  if (data) return data;
  if (error && 'fehler' in error) throw new Eingabefehler(error.fehler);
  throw new Error(error && 'meldung' in error ? error.meldung : `Speichern fehlgeschlagen (${response.status}).`);
}

/** Erfasst eine Kündigung. Ohne Termin gilt bei Laufzeitverträgen das aktuelle Laufzeitende. */
export async function kuendigen(id: string, kuendigungstermin?: string) {
  const { data, error, response } = await api.POST('/vertraege/{id}/kuendigung', {
    params: { path: { id } },
    body: kuendigungstermin ? { kuendigungstermin } : {},
  });
  if (data) return data;
  if (error && 'fehler' in error) throw new Eingabefehler(error.fehler);
  throw new Error(error && 'meldung' in error ? error.meldung : `Kündigen fehlgeschlagen (${response.status}).`);
}

export async function kuendigungZuruecknehmen(id: string) {
  const { data, error, response } = await api.DELETE('/vertraege/{id}/kuendigung', { params: { path: { id } } });
  if (data) return data;
  throw new Error(error?.meldung ?? `Zurücknehmen fehlgeschlagen (${response.status}).`);
}

/** Meldet mit Passwort und Code an. Bei Erfolg setzt das Backend das Session-Cookie. */
export async function anmelden(passwort: string, code: string) {
  const { error, response } = await api.POST('/session', { body: { passwort, code } });
  if (response.ok) return;
  throw new Error(error && 'meldung' in error ? error.meldung : `Anmelden fehlgeschlagen (${response.status}).`);
}

export async function abmelden() {
  await api.DELETE('/session');
}

/** Die Einstellungen. Ohne gespeicherte gelten die Standardwerte des Backends. */
export const einstellungenAbfrage = queryOptions({
  queryKey: ['einstellungen'],
  queryFn: async () => {
    const { data, error } = await api.GET('/einstellungen');
    if (error || !data) throw new Error('Die Einstellungen konnten nicht geladen werden.');
    return data;
  },
});

export async function einstellungenSpeichern(einstellungen: EinstellungenEingabe) {
  const { data, error, response } = await api.PUT('/einstellungen', { body: einstellungen });
  if (data) return data;
  if (error && 'fehler' in error) throw new Eingabefehler(error.fehler);
  throw new Error(error && 'meldung' in error ? error.meldung : `Speichern fehlgeschlagen (${response.status}).`);
}

/** Schickt die Test-Benachrichtigung über den Benachrichtigungskanal an den gespeicherten Empfänger. */
export async function testBenachrichtigungSenden(benachrichtigungskanal: Benachrichtigungskanalart) {
  const { error, response } = await api.POST('/einstellungen/test-benachrichtigung', { body: { benachrichtigungskanal } });
  if (response.ok) return;
  throw new Error(error && 'meldung' in error ? error.meldung : `Senden fehlgeschlagen (${response.status}).`);
}

/** Die Absenderdaten fehlen: Das Kündigungsschreiben braucht zuerst Name und Anschrift in den Einstellungen. */
export class AbsenderdatenFehlen extends Error {}

async function kuendigungsschreiben<T extends 'text' | 'blob'>(id: string, accept: string, parseAs: T) {
  const { data, error, response } = await api.GET('/vertraege/{id}/kuendigungsschreiben', {
    params: { path: { id } },
    headers: { Accept: accept },
    parseAs,
  });
  if (response.ok && data !== undefined) return { data, response };
  const meldung = typeof error === 'object' && error && 'meldung' in error ? String(error.meldung) : `Erzeugen fehlgeschlagen (${response.status}).`;
  throw response.status === 422 ? new AbsenderdatenFehlen(meldung) : new Error(meldung);
}

/** Das Kündigungsschreiben als kopierbarer Text. */
export const kuendigungsschreibenText = async (id: string) => (await kuendigungsschreiben(id, 'text/plain', 'text')).data as string;

/** Das Kündigungsschreiben als PDF, mit dem Dateinamen, den das Backend vorschlägt. */
export async function kuendigungsschreibenPdf(id: string) {
  const { data, response } = await kuendigungsschreiben(id, 'application/pdf', 'blob');
  const dateiname = /filename="?([^";]+)"?/.exec(response.headers.get('Content-Disposition') ?? '')?.[1] ?? 'Kuendigung.pdf';
  return { pdf: data as Blob, dateiname };
}
