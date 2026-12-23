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

/** ID des aktiven Projekts oder undefined, solange noch keins feststeht. */
export function useActiveProjectId(): string | undefined {
  return useContext(ProjectContext)?.activeProject?.id;
}

/** Projektrollen der Person im aktiven Projekt. */
export function useActiveProjectRoles(): string[] {
  return useContext(ProjectContext)?.activeProject?.myRoles ?? [];
}

export function useProject() {
  const ctx = useContext(ProjectContext);
  if (!ctx) {
    throw new Error('useProject must be used within ProjectProvider');
  }
  return ctx;
}
