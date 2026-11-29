import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { RouterProvider } from '@tanstack/react-router';
import { MotionConfig } from 'motion/react';
import { router } from './router';
import { api } from './api/client';
import './index.css';

const queryClient = new QueryClient();

// Ohne gültige Session antwortet das Backend mit 401: dann zur Anmeldung, ausser die Anmeldung selbst ist gescheitert.
api.use({
  onResponse({ request, response }) {
    if (response.status === 401 && !new URL(request.url).pathname.endsWith('/session')) {
      queryClient.clear();
      void router.navigate({ to: '/anmelden' });
    }
  },
});

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      {/* Bewegung nur, wenn das System sie nicht reduziert haben will. */}
      <MotionConfig reducedMotion="user">
        <RouterProvider router={router} />
      </MotionConfig>
    </QueryClientProvider>
  </StrictMode>,
);
