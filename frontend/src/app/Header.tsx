import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { LogOut, Menu } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { usePersona } from '@/app/personaContext';
import { ROLE_LABEL } from '@/app/roleLabels';
import { ThemeToggle } from './ThemeToggle';
import { PageInfoButton } from './PageInfoButton';
import { JiraStatusBadge } from '@/features/integrations/JiraStatusBadge';
import { ProjectSwitcher } from '@/components/ProjectSwitcher';

export function Header({ onOpenNavigation }: { onOpenNavigation?: () => void }) {
  const { persona, username, logout } = usePersona();
  const [q, setQ] = useState('');
  const [logoutFailed, setLogoutFailed] = useState(false);
  const navigate = useNavigate();

  function search(e: FormEvent) {
    e.preventDefault();
    const key = q.trim().toUpperCase();
    const normalized = /^\d+$/.test(key) ? `PROJ-${key}` : key;
    if (/^PROJ-\d+$/.test(normalized)) navigate(`/items/${normalized}`);
  }

  async function signOut() {
    setLogoutFailed(false);
    try {
      await logout(); // the provider also clears the query cache
    } catch {
      setLogoutFailed(true);
    }
  }

  return (
    <header className="flex min-w-0 flex-wrap items-center gap-2 border-b border-border bg-card px-3 py-2 md:gap-3 md:px-6 md:py-3">
      <Button type="button" variant="ghost" size="icon" aria-label="Navigation öffnen" onClick={onOpenNavigation} className="md:hidden">
        <Menu className="size-5" aria-hidden />
      </Button>
      <ProjectSwitcher />
      <form role="search" onSubmit={search} className="hidden items-center gap-2 lg:flex">
        <Label htmlFor="quick" className="sr-only">Feature suchen</Label>
        <Input id="quick" value={q} onChange={(e) => setQ(e.target.value)} placeholder="PROJ-… öffnen" className="w-48" />
      </form>
      <div className="ml-auto flex min-w-0 flex-wrap items-center justify-end gap-1 sm:gap-2">
        {logoutFailed && (
          <p role="alert" className="text-sm text-destructive">
            Abmelden fehlgeschlagen. Bitte erneut versuchen.
          </p>
        )}
        <JiraStatusBadge />
        <PageInfoButton />
        <ThemeToggle />
        <span className="hidden text-sm text-muted-foreground xl:inline">
          {persona ? `${persona.name} · ${ROLE_LABEL[persona.role]}` : username}
        </span>
        <Button variant="ghost" size="sm" onClick={signOut}>
          <LogOut className="size-4" aria-hidden /> <span className="hidden sm:inline">Abmelden</span>
        </Button>
      </div>
    </header>
  );
}
