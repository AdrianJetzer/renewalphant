import { createRootRoute, createRoute, createRouter, Outlet } from '@tanstack/react-router';
import { startseitenSuche, wahlAusAdresse, type Wahl } from '@/lib/ausschnitt';
import { Startseite } from '@/routes/Startseite';
import { Archiv } from '@/routes/Archiv';
import { Anmelden } from '@/routes/Anmelden';
import { EinstellungenSeite } from '@/routes/EinstellungenSeite';
import { VertragBearbeiten, VertragNeu } from '@/routes/VertragSeiten';

const wurzel = createRootRoute({ component: Outlet });

const startseite = createRoute({
  getParentRoute: () => wurzel,
  path: '/',
  // ?zeitraum wählt den Zeitstrahl; ohne ihn (oder mit unbekanntem Wert) gilt 1 Monat. Der Schlüssel steht immer im Ergebnis,
  // auch als undefined: Der Router legt die rohen Parameter darunter, ein ungültiger Wert bliebe sonst stehen.
  validateSearch: (suche: Record<string, unknown>): { zeitraum?: Wahl } => ({ zeitraum: startseitenSuche(wahlAusAdresse(suche.zeitraum)).zeitraum }),
  component: Startseite,
});

const vertragNeu = createRoute({ getParentRoute: () => wurzel, path: '/vertraege/neu', component: VertragNeu });

const vertragBearbeiten = createRoute({
  getParentRoute: () => wurzel,
  path: '/vertraege/$id',
  // Aus der Kopfkarte: ?schreiben erzeugt gleich das Kündigungsschreiben, ?kuendigen öffnet das Formular für die Kündigung.
  // Vom Zeitstrahl: ?zurueck ist dessen Wahl, damit Speichern und Abbrechen zur selben Wahl zurückführen.
  validateSearch: (suche: Record<string, unknown>): { schreiben?: boolean; kuendigen?: boolean; zurueck?: Wahl } => ({
    ...(suche.schreiben ? { schreiben: true } : {}),
    ...(suche.kuendigen ? { kuendigen: true } : {}),
    ...(suche.zurueck === undefined ? {} : { zurueck: startseitenSuche(wahlAusAdresse(suche.zurueck)).zeitraum }),
  }),
  component: function Seite() {
    const { id } = vertragBearbeiten.useParams();
    const { schreiben, kuendigen, zurueck } = vertragBearbeiten.useSearch();
    return <VertragBearbeiten id={id} schreiben={!!schreiben} kuendigen={!!kuendigen} zurueck={zurueck} />;
  },
});

const archiv = createRoute({ getParentRoute: () => wurzel, path: '/archiv', component: Archiv });

const anmeldeseite = createRoute({ getParentRoute: () => wurzel, path: '/anmelden', component: Anmelden });

const einstellungen = createRoute({ getParentRoute: () => wurzel, path: '/einstellungen', component: EinstellungenSeite });

export const router = createRouter({ routeTree: wurzel.addChildren([startseite, vertragNeu, vertragBearbeiten, archiv, anmeldeseite, einstellungen]) });

declare module '@tanstack/react-router' {
  interface Register {
    router: typeof router;
  }
}
