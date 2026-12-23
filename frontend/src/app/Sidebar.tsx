import { ProjectSwitcher } from '@/components/ProjectSwitcher';
import { NavLink } from 'react-router';
import { Home, Inbox, Map as MapIcon, Repeat, KanbanSquare, CheckCircle2, FlaskConical, MessageSquareCode, Rocket, Archive, TrendingUp, Plus, Users, FolderKanban, Key, BookOpen, Settings2, Search } from 'lucide-react';
import type { ComponentType } from 'react';
import { usePersona } from '@/app/personaContext';

type Item = { to: string; label: string; icon: ComponentType<{ className?: string }>; count?: number; onNavigate?: () => void };

function NavItem({ to, label, icon: Icon, count, onNavigate }: Item) {
  return (
    <NavLink
      to={to}
      end={to === '/'}
      aria-label={count ? `${label}, ${count} offen` : label}
      onClick={onNavigate}
      className={({ isActive }) =>
        `flex items-center gap-2 rounded-lg px-3 py-2 text-sm ${isActive ? 'bg-secondary text-secondary-foreground font-medium' : 'text-foreground hover:bg-muted'}`}
    >
      <Icon className="size-4" aria-hidden />
      <span className="flex-1">{label}</span>
      {count ? <span className="rounded-full bg-danger-bg px-2 text-xs font-semibold text-danger" aria-hidden>{count}</span> : null}
    </NavLink>
  );
}

export function Sidebar({ approvals, onNavigate }: { approvals: number; onNavigate?: () => void }) {
  const { admin, auditor } = usePersona();
  return (
    <nav aria-label="Hauptnavigation" className="flex h-full w-60 flex-col gap-1 border-r border-border bg-card p-3">
      <div className="mb-3 px-2 text-base font-bold">◆ SpecLab</div>
      <NavLink to="/neu/feature" onClick={onNavigate} className="mb-3 flex items-center justify-center gap-2 rounded-lg bg-primary px-3 py-2 text-sm font-medium text-primary-foreground">
        <Plus className="size-4" aria-hidden /> Neu anlegen
      </NavLink>
      <p className="px-3 pt-2 text-xs font-semibold uppercase tracking-wide text-muted-foreground">Arbeiten</p>
      <NavItem to="/" label="Mein Tag" icon={Home} onNavigate={onNavigate} />
      <NavItem to="/posteingang" label="Posteingang" icon={Inbox} onNavigate={onNavigate} />
      <NavItem to="/board" label="Board" icon={KanbanSquare} onNavigate={onNavigate} />
      <NavItem to="/zyklen" label="Zyklen" icon={Repeat} onNavigate={onNavigate} />
      <NavItem to="/roadmap" label="Roadmap" icon={MapIcon} onNavigate={onNavigate} />
      <NavItem to="/freigaben" label="Freigaben" icon={CheckCircle2} count={approvals} onNavigate={onNavigate} />
      <NavItem to="/abnahmen" label="Abnahmen" icon={FlaskConical} onNavigate={onNavigate} />
      <p className="px-3 pt-4 text-xs font-semibold uppercase tracking-wide text-muted-foreground">Wissen</p>
      <NavItem to="/wissen" label="Wissensbasis" icon={BookOpen} onNavigate={onNavigate} />
      <NavItem to="/suche" label="Suche" icon={Search} onNavigate={onNavigate} />
      <NavItem to="/projects" label="Projekte" icon={FolderKanban} onNavigate={onNavigate} />
      <NavItem to="/tokens" label="API-Tokens" icon={Key} onNavigate={onNavigate} />
      <NavItem to="/ask" label="Fragen /ask" icon={MessageSquareCode} onNavigate={onNavigate} />
      <NavItem to="/versionen" label="Versionen" icon={Rocket} onNavigate={onNavigate} />
      <NavItem to="/archiv" label="Archiv" icon={Archive} onNavigate={onNavigate} />
      <NavItem to="/trends" label="Trends" icon={TrendingUp} onNavigate={onNavigate} />
      {admin && <NavItem to="/admin/users" label="Konten" icon={Users} onNavigate={onNavigate} />}
      {admin && <NavItem to="/admin/webhooks" label="Webhooks" icon={Rocket} onNavigate={onNavigate} />}
      {admin && <NavItem to="/admin/settings" label="Einstellungen" icon={Settings2} onNavigate={onNavigate} />}
      {(admin || auditor) && <NavItem to="/audit" label="Audit-Log" icon={Archive} onNavigate={onNavigate} />}
      <div className="mt-auto border-t border-border pt-3">
        <ProjectSwitcher />
      </div>
    </nav>
  );
}
