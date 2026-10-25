import { FolderKanban } from 'lucide-react';
import { useProject } from '@/app/projectContext';

export function ProjectSwitcher() {
  const { projects, activeProject, setActiveProjectId, loading, error, refreshProjects } = useProject();

  if (loading) {
    return <div className="h-8 w-36 animate-pulse rounded bg-muted" />;
  }

  if (projects.length === 0 && !error) {
    return null;
  }

  return (
    <div className="flex flex-col gap-1">
      {projects.length > 0 && (
        <div className="flex items-center gap-1.5 rounded-md border border-input bg-background px-2.5 py-1 text-sm shadow-sm hover:bg-accent/50">
          <FolderKanban className="size-4 text-muted-foreground shrink-0" aria-hidden />
          <select
            aria-label="Aktives Projekt auswählen"
            value={activeProject?.id || ''}
            onChange={(e) => setActiveProjectId(e.target.value)}
            className="cursor-pointer bg-transparent font-medium text-foreground focus:outline-none"
          >
            {projects.map((p) => (
              <option key={p.id} value={p.id} className="bg-popover text-popover-foreground">
                {p.key} – {p.name}
              </option>
            ))}
          </select>
        </div>
      )}
      {error && (
        <div role="alert" className="flex items-center gap-2 text-xs text-destructive">
          <span>{error}</span>
          <button type="button" onClick={() => void refreshProjects()} className="underline underline-offset-2">
            Erneut versuchen
          </button>
        </div>
      )}
    </div>
  );
}
