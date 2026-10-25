import { useEffect, useState, type ReactNode } from 'react';
import type { ProjectView } from '@/api/types';
import { listProjects } from '@/api/projectApi';
import { ProjectContext } from './projectContext';

const PROJECTS_LOAD_ERROR = 'Projekte konnten nicht geladen werden. Bitte Verbindung prüfen und erneut versuchen.';

const STORAGE_KEY = 'speclab:active-project-id';

export function ProjectProvider({ children }: { children: ReactNode }) {
  const [projects, setProjects] = useState<ProjectView[]>([]);
  const [activeProjectId, setActiveProjectIdState] = useState<string | null>(() => {
    return typeof localStorage !== 'undefined' ? localStorage.getItem(STORAGE_KEY) : null;
  });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  function applyProjects(list: ProjectView[]) {
    setProjects(list);
    if (list.length > 0) {
      setActiveProjectIdState((prev) => {
        if (prev && list.some((p) => p.id === prev)) {
          return prev;
        }
        const defaultProj = list[0].id;
        if (typeof localStorage !== 'undefined') {
          localStorage.setItem(STORAGE_KEY, defaultProj);
        }
        return defaultProj;
      });
    } else {
      setActiveProjectIdState(null);
      if (typeof localStorage !== 'undefined') {
        localStorage.removeItem(STORAGE_KEY);
      }
    }
  }

  async function refreshProjects() {
    try {
      applyProjects(await listProjects());
      setError(null);
    } catch {
      setError(PROJECTS_LOAD_ERROR);
    } finally {
      setLoading(false);
    }
  }

  // Only the promise callbacks set state, never the effect body itself.
  useEffect(() => {
    let active = true;
    listProjects()
      .then((list) => {
        if (active) {
          applyProjects(list);
          setError(null);
        }
      })
      .catch(() => { if (active) setError(PROJECTS_LOAD_ERROR); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, []);

  function setActiveProjectId(id: string) {
    setActiveProjectIdState(id);
    if (typeof localStorage !== 'undefined') {
      localStorage.setItem(STORAGE_KEY, id);
    }
  }

  const activeProject =
    (activeProjectId ? projects.find((p) => p.id === activeProjectId) : null) ||
    (projects.length > 0 ? projects[0] : null);

  return (
    <ProjectContext.Provider
      value={{
        projects,
        activeProject,
        setActiveProjectId,
        loading,
        error,
        refreshProjects,
      }}
    >
      {children}
    </ProjectContext.Provider>
  );
}
