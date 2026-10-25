import { NavLink } from 'react-router';
import { Home, KanbanSquare, CheckCircle2, FlaskConical, MessageSquareCode, Rocket, Archive, TrendingUp, Plus, Users, FolderKanban, Key, BookOpen, Settings2, Search } from 'lucide-react';
import type { ComponentType } from 'react';
import { usePersona } from '@/app/personaContext';

type Item = { to: string; label: string; icon: ComponentType<{ className?: string }>; count?: number };

function NavItem({ to, label, icon: Icon, count }: Item) {
  return (
    <NavLink
      to={to}
      end={to === '/'}
      aria-label={count ? `${label}, ${count} offen` : label}
      className={({ isActive }) =>
        `flex items-center gap-2 rounded-lg px-3 py-2 text-sm ${isActive ? 'bg-secondary text-secondary-foreground font-medium' : 'text-foreground hover:bg-muted'}`}
    >
      <Icon className="size-4" aria-hidden />
      <span className="flex-1">{label}</span>
      {count ? <span className="rounded-full bg-danger-bg px-2 text-xs font-semibold text-danger" aria-hidden>{count}</span> : null}
    </NavLink>
  );
}

export function Sidebar({ approvals }: { approvals: number }) {
  const { admin, auditor } = usePersona();
  return (
    <nav aria-label="Hauptnavigation" className="flex h-full w-60 flex-col gap-1 border-r border-border bg-card p-3">
      <div className="mb-3 px-2 text-base font-bold">◆ SpecLab</div>
      <NavLink to="/neu/feature" className="mb-3 flex items-center justify-center gap-2 rounded-lg bg-primary px-3 py-2 text-sm font-medium text-primary-foreground">
        <Plus className="size-4" aria-hidden /> Neu anlegen
      </NavLink>
      <p className="px-3 pt-2 text-xs font-semibold uppercase tracking-wide text-muted-foreground">Arbeiten</p>
      <NavItem to="/" label="Mein Tag" icon={Home} />
      <NavItem to="/board" label="Board" icon={KanbanSquare} />
      <NavItem to="/freigaben" label="Freigaben" icon={CheckCircle2} count={approvals} />
      <NavItem to="/abnahmen" label="Abnahmen" icon={FlaskConical} />
      <p className="px-3 pt-4 text-xs font-semibold uppercase tracking-wide text-muted-foreground">Wissen</p>
      <NavItem to="/wissen" label="Wissensbasis" icon={BookOpen} />
      <NavItem to="/suche" label="Suche" icon={Search} />
      <NavItem to="/projects" label="Projekte" icon={FolderKanban} />
      <NavItem to="/tokens" label="API-Tokens" icon={Key} />
      <NavItem to="/ask" label="Fragen /ask" icon={MessageSquareCode} />
      <NavItem to="/versionen" label="Versionen" icon={Rocket} />
      <NavItem to="/archiv" label="Archiv" icon={Archive} />
      <NavItem to="/trends" label="Trends" icon={TrendingUp} />
      {admin && <NavItem to="/admin/users" label="Konten" icon={Users} />}
      {admin && <NavItem to="/admin/settings" label="Einstellungen" icon={Settings2} />}
      {(admin || auditor) && <NavItem to="/audit" label="Audit-Log" icon={Archive} />}
    </nav>
  );
}
