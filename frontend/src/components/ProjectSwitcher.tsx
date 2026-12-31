import { FolderKanban } from 'lucide-react';
import { useProjectOptional } from '@/app/projectContext';

/**
 * Alle Projekte, in denen die Person Mitglied ist, unten in der Seitenleiste. Das aktive Projekt
 * bestimmt Board, Mein Tag, Freigaben und die Rolle, mit der gearbeitet wird.
 */
export function ProjectSwitcher() {
  const ctx = useProjectOptional();
  // Ohne Projekt-Provider (z. B. isolierte Ansichten) gibt es nichts anzuzeigen.
  if (!ctx) return null;
  const { projects, activeProject, setActiveProjectId, loading, error, refreshProjects } = ctx;

  if (loading) {
    return <div className="h-16 animate-pulse rounded bg-muted" />;
  }

  if (error) {
    return (
      <div role="alert" className="space-y-1 text-xs text-destructive">
        <p>{error}</p>
        <button type="button" onClick={() => void refreshProjects()} className="underline underline-offset-2">
          Erneut versuchen
        </button>
      </div>
    );
  }

  if (projects.length === 0) {
    return <p className="px-2 text-xs text-muted-foreground">Du bist noch in keinem Projekt.</p>;
  }

  return (
    <section aria-labelledby="sidebar-projects" className="space-y-1">
      <h2 id="sidebar-projects" className="flex items-center gap-1.5 px-2 text-xs font-semibold uppercase tracking-wide text-muted-foreground">
        <FolderKanban className="size-3.5" aria-hidden /> Projekte
      </h2>
      <ul className="space-y-1">
        {projects.map((p) => {
          const active = p.id === activeProject?.id;
          const roles = p.myRoles && p.myRoles.length > 0 ? p.myRoles.join(' · ') : 'keine Rolle';
          return (
            <li key={p.id}>
              <button
                type="button"
                aria-pressed={active}
                onClick={() => setActiveProjectId(p.id)}
                className={`w-full rounded-lg px-2 py-1.5 text-left text-sm transition-colors ${
                  active ? 'bg-primary/10 text-primary' : 'hover:bg-accent'
                }`}
              >
                <span className="flex items-center gap-2">
                  <span className="font-mono text-xs font-bold">{p.key}</span>
                  <span className="truncate font-medium">{p.name}</span>
                </span>
                <span className="block truncate text-xs text-muted-foreground">Deine Rolle: {roles}</span>
              </button>
            </li>
          );
        })}
      </ul>
    </section>
  );
}
