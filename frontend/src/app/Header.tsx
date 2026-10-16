import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';
import { usePersona, ROLE_LABEL } from './PersonaProvider';
import { ThemeToggle } from './ThemeToggle';

export function Header() {
  const { persona, personas, setPersonaId } = usePersona();
  const [q, setQ] = useState('');
  const navigate = useNavigate();

  function search(e: FormEvent) {
    e.preventDefault();
    const key = q.trim().toUpperCase();
    const normalized = /^\d+$/.test(key) ? `PROJ-${key}` : key;
    if (/^PROJ-\d+$/.test(normalized)) navigate(`/items/${normalized}`);
  }

  return (
    <header className="flex items-center gap-3 border-b border-border bg-card px-6 py-3">
      <form role="search" onSubmit={search} className="flex items-center gap-2">
        <Label htmlFor="quick" className="sr-only">Feature suchen</Label>
        <Input id="quick" value={q} onChange={(e) => setQ(e.target.value)} placeholder="PROJ-… öffnen" className="w-48" />
      </form>
      <div className="ml-auto flex items-center gap-2">
        <ThemeToggle />
        <Label htmlFor="persona" className="text-sm text-muted-foreground">Ich bin</Label>
        <Select value={persona?.id} onValueChange={setPersonaId}>
          <SelectTrigger id="persona" className="w-40" aria-label="Person wechseln"><SelectValue placeholder="Person" /></SelectTrigger>
          <SelectContent>
            {personas.map((p) => (
              <SelectItem key={p.id} value={p.id}>{p.name} · {ROLE_LABEL[p.role]}</SelectItem>
            ))}
          </SelectContent>
        </Select>
      </div>
    </header>
  );
}
