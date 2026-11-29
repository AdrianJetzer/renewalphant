import { queryOptions } from '@tanstack/react-query';
import { api } from './client';

export const vertraegeAbfrage = queryOptions({
  queryKey: ['vertraege'],
  queryFn: async () => {
    const { data, error } = await api.GET('/vertraege');
    if (error || !data) throw new Error('Verträge konnten nicht geladen werden.');
    return data;
  },
});
