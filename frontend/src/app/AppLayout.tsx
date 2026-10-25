import { Outlet } from 'react-router';
import { Toaster } from '@/components/ui/sonner';
import { Sidebar } from './Sidebar';
import { CommandPalette } from './CommandPalette';
import { Header } from './Header';
import { usePersona } from '@/app/personaContext';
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

export function AppLayout({ approvals = 0 }: { approvals?: number }) {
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
        <CommandPalette />
        <div className="flex min-w-0 flex-1 flex-col">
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
