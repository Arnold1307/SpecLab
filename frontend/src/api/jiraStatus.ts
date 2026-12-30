import { useQuery } from '@tanstack/react-query';
import { apiFetch } from './client';

/**
 * Hand-typed: GET /api/integrations/jira/status is not in schema.d.ts yet (regenerate with npm run api:gen once
 * the backend runs). Mirrors JiraStatusController.JiraStatusView.
 */
export interface JiraLinkStatus {
  enabled: boolean;
  lastSuccessAt: string | null;
  lastErrorAt: string | null;
  lastError: string | null;
  consecutiveFailures: number;
  nextAttemptAt: string | null;
}

export async function fetchJiraStatus(): Promise<JiraLinkStatus> {
  const response = await apiFetch('/api/integrations/jira/status');
  if (!response.ok) throw new Error(`Jira-Status nicht abrufbar (HTTP ${response.status})`);
  return (await response.json()) as JiraLinkStatus;
}

export const useJiraStatus = () =>
  useQuery({
    queryKey: ['jira-status'],
    queryFn: fetchJiraStatus,
    refetchInterval: 60_000,
    retry: false,
  });
