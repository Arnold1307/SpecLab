import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { RouterProvider } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { PersonaProvider } from '@/app/PersonaProvider';
import { router } from '@/app/router';
import '@fontsource-variable/inter';
import './index.css';

const queryClient = new QueryClient({ defaultOptions: { queries: { staleTime: 5_000, retry: 1 } } });

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <PersonaProvider>
        <RouterProvider router={router} />
      </PersonaProvider>
    </QueryClientProvider>
  </StrictMode>,
);
