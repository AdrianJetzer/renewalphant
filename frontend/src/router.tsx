import { createRootRoute, createRoute, createRouter, Outlet } from '@tanstack/react-router';
import { Startseite } from '@/routes/Startseite';
import { Archiv } from '@/routes/Archiv';
import { Anmelden } from '@/routes/Anmelden';
import { VertragBearbeiten, VertragNeu } from '@/routes/VertragSeiten';

const wurzel = createRootRoute({ component: Outlet });

const startseite = createRoute({ getParentRoute: () => wurzel, path: '/', component: Startseite });

const vertragNeu = createRoute({ getParentRoute: () => wurzel, path: '/vertraege/neu', component: VertragNeu });

const vertragBearbeiten = createRoute({
  getParentRoute: () => wurzel,
  path: '/vertraege/$id',
  component: function Seite() {
    const { id } = vertragBearbeiten.useParams();
    return <VertragBearbeiten id={id} />;
  },
});

const archiv = createRoute({ getParentRoute: () => wurzel, path: '/archiv', component: Archiv });

const anmeldeseite = createRoute({ getParentRoute: () => wurzel, path: '/anmelden', component: Anmelden });

export const router = createRouter({ routeTree: wurzel.addChildren([startseite, vertragNeu, vertragBearbeiten, archiv, anmeldeseite]) });

declare module '@tanstack/react-router' {
  interface Register {
    router: typeof router;
  }
}
