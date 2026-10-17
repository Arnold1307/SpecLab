import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { useQueryClient } from '@tanstack/react-query';
import { LogOut } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { usePersona, ROLE_LABEL } from './PersonaProvider';
import { ThemeToggle } from './ThemeToggle';

export function Header() {
  const { persona, username, logout } = usePersona();
  const queryClient = useQueryClient();
  const [q, setQ] = useState('');
  const navigate = useNavigate();

  function search(e: FormEvent) {
    e.preventDefault();
    const key = q.trim().toUpperCase();
    const normalized = /^\d+$/.test(key) ? `PROJ-${key}` : key;
    if (/^PROJ-\d+$/.test(normalized)) navigate(`/items/${normalized}`);
  }

  async function signOut() {
    await logout();
    // Drop the previous user's cached data; the next login loads fresh.
    queryClient.clear();
  }

  return (
    <header className="flex items-center gap-3 border-b border-border bg-card px-6 py-3">
      <form role="search" onSubmit={search} className="flex items-center gap-2">
        <Label htmlFor="quick" className="sr-only">Feature suchen</Label>
        <Input id="quick" value={q} onChange={(e) => setQ(e.target.value)} placeholder="PROJ-… öffnen" className="w-48" />
      </form>
      <div className="ml-auto flex items-center gap-2">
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
