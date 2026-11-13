import { useState } from 'react';
import { Outlet } from 'react-router';
import { Toaster } from '@/components/ui/sonner';
import { Sidebar } from './Sidebar';
import { CommandPalette } from './CommandPalette';
import { Header } from './Header';
import { usePersona } from '@/app/personaContext';
import { ProjectProvider } from './ProjectProvider';
import LoginPage from '@/pages/LoginPage';
import { Sheet, SheetContent, SheetDescription, SheetTitle } from '@/components/ui/sheet';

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
  const [navigationOpen, setNavigationOpen] = useState(false);
  if (status === 'loading') return <SessionCheck />;
  if (status === 'anonymous') return <LoginPage />;

  return (
    <ProjectProvider>
      <div className="flex h-dvh min-w-0 overflow-hidden">
        <a
          href="#main"
          className="sr-only focus:not-sr-only focus:absolute focus:left-2 focus:top-2 focus:rounded focus:bg-card focus:p-2"
        >
          Zum Inhalt springen
        </a>
        <aside className="hidden h-full shrink-0 md:block">
          <Sidebar approvals={approvals} />
        </aside>
        <Sheet open={navigationOpen} onOpenChange={setNavigationOpen}>
          <SheetContent side="left" className="w-64 max-w-[85vw] p-3 md:hidden">
            <SheetTitle className="sr-only">Hauptnavigation</SheetTitle>
            <SheetDescription className="sr-only">Seite im SpecLab auswählen</SheetDescription>
            <Sidebar approvals={approvals} onNavigate={() => setNavigationOpen(false)} />
          </SheetContent>
        </Sheet>
        <CommandPalette />
        <div className="flex min-w-0 flex-1 flex-col">
          <Header onOpenNavigation={() => setNavigationOpen(true)} />
          <main id="main" tabIndex={-1} className="min-w-0 flex-1 overflow-auto p-4 md:p-6">
            <Outlet />
          </main>
        </div>
        <Toaster />
      </div>
    </ProjectProvider>
  );
}
