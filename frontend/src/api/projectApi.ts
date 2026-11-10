import { apiFetch } from './client';
import { ApiError } from './problem';
import type { ProblemBody } from './problem';
import type {
  ProjectView,
  ProjectDetailView,
  ProjectMembershipView,
  ProjectGroupMappingView,
  ProjectRole,
} from './types';

async function handleResponse<T>(res: Response): Promise<T> {
  if (!res.ok) {
    let errBody: ProblemBody | undefined;
    try {
      errBody = await res.json();
    } catch {
      // not JSON
    }
    throw new ApiError(
      res.status,
      errBody?.title ?? 'API-Fehler',
      errBody?.detail ?? `Anfrage fehlgeschlagen (${res.status})`,
      errBody?.fields,
    );
  }
  if (res.status === 204) {
    return undefined as unknown as T;
  }
  return res.json() as Promise<T>;
}

export async function listProjects(): Promise<ProjectView[]> {
  const res = await apiFetch('/api/projects');
  return handleResponse<ProjectView[]>(res);
}

export async function getProject(id: string): Promise<ProjectDetailView> {
  const res = await apiFetch(`/api/projects/${id}`);
  return handleResponse<ProjectDetailView>(res);
}

export async function createProject(body: {
  key: string;
  name: string;
  description?: string;
  defaultWorkflowTemplate: string;
}): Promise<ProjectView> {
  const res = await apiFetch('/api/projects', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  });
  return handleResponse<ProjectView>(res);
}

export async function getProjectMembers(id: string): Promise<ProjectMembershipView[]> {
  const res = await apiFetch(`/api/projects/${id}/members`);
  return handleResponse<ProjectMembershipView[]>(res);
}

/** Adds a member by name and e-mail (an existing persona with that e-mail is reused). */
export async function addProjectMemberByContact(
  id: string,
  member: { name: string; email: string; roles: ProjectRole[] },
): Promise<void> {
  const res = await apiFetch(`/api/projects/${id}/members`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(member),
  });
  return handleResponse<void>(res);
}

export async function removeProjectMember(id: string, personaId: string): Promise<void> {
  const res = await apiFetch(`/api/projects/${id}/members/${personaId}`, {
    method: 'DELETE',
  });
  return handleResponse<void>(res);
}

export async function getProjectMappings(id: string): Promise<ProjectGroupMappingView[]> {
  const res = await apiFetch(`/api/projects/${id}/mappings`);
  return handleResponse<ProjectGroupMappingView[]>(res);
}

export async function addOrUpdateProjectMapping(
  id: string,
  idpGroup: string,
  roles: ProjectRole[],
): Promise<void> {
  const res = await apiFetch(`/api/projects/${id}/mappings`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ idpGroup, roles }),
  });
  return handleResponse<void>(res);
}

export async function removeProjectMapping(id: string, idpGroup: string): Promise<void> {
  const res = await apiFetch(`/api/projects/${id}/mappings/${idpGroup}`, {
    method: 'DELETE',
  });
  return handleResponse<void>(res);
}
