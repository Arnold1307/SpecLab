import { FolderKanban } from 'lucide-react';
import { useProject } from '@/app/ProjectProvider';

export function ProjectSwitcher() {
  const { projects, activeProject, setActiveProjectId, loading } = useProject();

  if (loading) {
    return <div className="h-8 w-36 animate-pulse rounded bg-muted" />;
  }

  if (projects.length === 0) {
    return null;
  }

  return (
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
  );
}
