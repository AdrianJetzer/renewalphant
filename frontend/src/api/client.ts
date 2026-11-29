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
export type Uebersicht = Schemas['Uebersicht'];
export type Frist = Schemas['Frist'];
export type Ereignis = Schemas['Ereignis'];
export type Kosten = Schemas['Kosten'];
export type Einstellungen = Readable<Schemas['Einstellungen']>;
/** Was der Client speichert: ohne den Stand der Kurse, den setzt der Server. */
export type EinstellungenEingabe = Writable<Schemas['Einstellungen']>;
export type Waehrung = Schemas['Waehrung'];
export type Benachrichtigungskanalart = Schemas['Benachrichtigungskanalart'];
