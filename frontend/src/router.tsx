import { createRootRoute, createRoute, createRouter, Outlet } from '@tanstack/react-router';
import { Startseite } from '@/routes/Startseite';

const wurzel = createRootRoute({ component: Outlet });

const startseite = createRoute({ getParentRoute: () => wurzel, path: '/', component: Startseite });

export const router = createRouter({ routeTree: wurzel.addChildren([startseite]) });

declare module '@tanstack/react-router' {
  interface Register {
    router: typeof router;
  }
}
