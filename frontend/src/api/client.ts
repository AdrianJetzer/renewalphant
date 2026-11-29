import createClient from 'openapi-fetch';
import type { Readable, Writable } from 'openapi-typescript-helpers';
import type { components, paths } from './schema';

/** Typ-Client, generiert aus api/openapi.yaml (ADR-0001). */
export const api = createClient<paths>({ baseUrl: '/api' });

type Schemas = components['schemas'];

/** Ein Vertrag, wie ihn das Backend liefert, mit abgeleiteten Werten. */
export type Vertrag = Readable<Schemas['Vertrag']>;
/** Ein Vertrag, wie ihn der Client schickt: ohne die nur lesbaren Felder. */
export type VertragEingabe = Writable<Schemas['Vertrag']>;
export type Zahlungsintervall = Schemas['Zahlungsintervall'];
export type Laufzeitmodell = Writable<Schemas['Laufzeitmodell']>;
export type Kuendigungsfrist = Schemas['Kuendigungsfrist'];
