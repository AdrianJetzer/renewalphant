import { createRootRoute, createRoute, createRouter, Outlet } from '@tanstack/react-router';
import { Startseite } from '@/routes/Startseite';
import { Archiv } from '@/routes/Archiv';
import { Anmelden } from '@/routes/Anmelden';
import { EinstellungenSeite } from '@/routes/EinstellungenSeite';
import { VertragBearbeiten, VertragNeu } from '@/routes/VertragSeiten';

const wurzel = createRootRoute({ component: Outlet });

const startseite = createRoute({ getParentRoute: () => wurzel, path: '/', component: Startseite });

const vertragNeu = createRoute({ getParentRoute: () => wurzel, path: '/vertraege/neu', component: VertragNeu });

const vertragBearbeiten = createRoute({
  getParentRoute: () => wurzel,
  path: '/vertraege/$id',
  // Aus der Kopfkarte: ?schreiben erzeugt gleich das Kündigungsschreiben, ?kuendigen öffnet das Formular für die Kündigung.
  validateSearch: (suche: Record<string, unknown>): { schreiben?: boolean; kuendigen?: boolean } => ({
    ...(suche.schreiben ? { schreiben: true } : {}),
    ...(suche.kuendigen ? { kuendigen: true } : {}),
  }),
  component: function Seite() {
    const { id } = vertragBearbeiten.useParams();
    const { schreiben, kuendigen } = vertragBearbeiten.useSearch();
    return <VertragBearbeiten id={id} schreiben={!!schreiben} kuendigen={!!kuendigen} />;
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
