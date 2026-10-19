import { createContext, useContext, useEffect, useState, type ReactNode } from 'react';
import type { ProjectView } from '@/api/types';
import { listProjects } from '@/api/projectApi';

interface ProjectContextValue {
  projects: ProjectView[];
  activeProject: ProjectView | null;
  setActiveProjectId: (id: string) => void;
  loading: boolean;
  refreshProjects: () => Promise<void>;
}

const ProjectContext = createContext<ProjectContextValue | null>(null);

const STORAGE_KEY = 'speclab:active-project-id';

export function ProjectProvider({ children }: { children: ReactNode }) {
  const [projects, setProjects] = useState<ProjectView[]>([]);
  const [activeProjectId, setActiveProjectIdState] = useState<string | null>(() => {
    return typeof localStorage !== 'undefined' ? localStorage.getItem(STORAGE_KEY) : null;
  });
  const [loading, setLoading] = useState(true);

  async function refreshProjects() {
    try {
      const list = await listProjects();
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
    } catch {
      // ignore
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    refreshProjects();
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
        refreshProjects,
      }}
    >
      {children}
    </ProjectContext.Provider>
  );
}

export function useProjectOptional() {
  return useContext(ProjectContext);
}

export function useProject() {
  const ctx = useContext(ProjectContext);
  if (!ctx) {
    throw new Error('useProject must be used within ProjectProvider');
  }
  return ctx;
}
