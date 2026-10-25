import { createContext, useContext } from 'react';
import type { ProjectView } from '@/api/types';

export interface ProjectContextValue {
  projects: ProjectView[];
  activeProject: ProjectView | null;
  setActiveProjectId: (id: string) => void;
  loading: boolean;
  error: string | null;
  refreshProjects: () => Promise<void>;
}

export const ProjectContext = createContext<ProjectContextValue | null>(null);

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
