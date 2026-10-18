import { Outlet } from 'react-router';
import { Toaster } from '@/components/ui/sonner';
import { Sidebar } from './Sidebar';
import { Header } from './Header';
import { usePersona } from './PersonaProvider';
import { ProjectProvider } from './ProjectProvider';
import LoginPage from '@/pages/LoginPage';

/** Neutral placeholder while /api/auth/me is pending; nothing protected renders before it. */
export function SessionCheck() {
  return (
    <p role="status" className="flex h-screen items-center justify-center text-sm text-muted-foreground">
      Anmeldung wird geprüft …
    </p>
  );
}

export function AppLayout({
  approvals = 0,
  scripted = false,
}: {
  approvals?: number;
  scripted?: boolean;
}) {
  const { status } = usePersona();
  if (status === 'loading') return <SessionCheck />;
  if (status === 'anonymous') return <LoginPage />;

  return (
    <ProjectProvider>
      <div className="flex h-screen">
        <a
          href="#main"
          className="sr-only focus:not-sr-only focus:absolute focus:left-2 focus:top-2 focus:rounded focus:bg-card focus:p-2"
        >
          Zum Inhalt springen
        </a>
        <Sidebar approvals={approvals} />
        <div className="flex min-w-0 flex-1 flex-col">
          {scripted && (
            <p role="note" className="bg-open-bg px-6 py-1 text-center text-sm text-open">
              Demo-Modus: Die KI antwortet mit vorbereiteten Antworten.
            </p>
          )}
          <Header />
          <main id="main" tabIndex={-1} className="flex-1 overflow-auto p-6">
            <Outlet />
          </main>
        </div>
        <Toaster />
      </div>
    </ProjectProvider>
  );
}
