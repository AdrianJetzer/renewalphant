import createClient from 'openapi-fetch';
import type { components, paths } from './schema';

/** Typ-Client, generiert aus api/openapi.yaml (ADR-0001). */
export const api = createClient<paths>({ baseUrl: '/api' });

export type Vertrag = components['schemas']['Vertrag'];
