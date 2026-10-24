import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { LogOut } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { usePersona } from '@/app/personaContext';
import { ROLE_LABEL } from '@/app/roleLabels';
import { ThemeToggle } from './ThemeToggle';
import { PageInfoButton } from './PageInfoButton';
import { JiraStatusBadge } from '@/features/integrations/JiraStatusBadge';
import { ProjectSwitcher } from '@/components/ProjectSwitcher';

export function Header() {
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
    <header className="flex items-center gap-3 border-b border-border bg-card px-6 py-3">
      <ProjectSwitcher />
      <form role="search" onSubmit={search} className="flex items-center gap-2">
        <Label htmlFor="quick" className="sr-only">Feature suchen</Label>
        <Input id="quick" value={q} onChange={(e) => setQ(e.target.value)} placeholder="PROJ-… öffnen" className="w-48" />
      </form>
      <div className="ml-auto flex items-center gap-2">
        {logoutFailed && (
          <p role="alert" className="text-sm text-destructive">
            Abmelden fehlgeschlagen. Bitte erneut versuchen.
          </p>
        )}
        <JiraStatusBadge />
        <PageInfoButton />
        <ThemeToggle />
        <span className="text-sm text-muted-foreground">
          {persona ? `${persona.name} · ${ROLE_LABEL[persona.role]}` : username}
        </span>
        <Button variant="ghost" size="sm" onClick={signOut}>
          <LogOut className="size-4" aria-hidden /> Abmelden
        </Button>
      </div>
    </header>
  );
}
