import { queryOptions } from '@tanstack/react-query';
import { api, type VertragEingabe } from './client';

export const vertraegeAbfrage = queryOptions({
  queryKey: ['vertraege'],
  queryFn: async () => {
    const { data, error } = await api.GET('/vertraege');
    if (error || !data) throw new Error('Verträge konnten nicht geladen werden.');
    return data;
  },
});

export const vertragAbfrage = (id: string) =>
  queryOptions({
    queryKey: ['vertraege', id],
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
