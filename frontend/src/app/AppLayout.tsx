import { Outlet } from 'react-router';
import { Toaster } from '@/components/ui/sonner';
import { Sidebar } from './Sidebar';
import { Header } from './Header';

export function AppLayout({ approvals = 0 }: { approvals?: number }) {
  return (
    <div className="flex h-screen">
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:left-2 focus:top-2 focus:rounded focus:bg-card focus:p-2">
        Zum Inhalt springen
      </a>
      <Sidebar approvals={approvals} />
      <div className="flex min-w-0 flex-1 flex-col">
        <Header />
        <main id="main" tabIndex={-1} className="flex-1 overflow-auto p-6"><Outlet /></main>
      </div>
      <Toaster richColors position="bottom-right" />
    </div>
  );
}
