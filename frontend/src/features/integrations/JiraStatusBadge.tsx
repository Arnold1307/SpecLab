import { useJiraStatus } from '@/api/jiraStatus';

/**
 * Shows the Jira link state in the header. Renders nothing while Jira is disabled (demo tickets) or when the
 * status itself cannot be loaded, for example while signed out.
 */
export function JiraStatusBadge() {
  const { data } = useJiraStatus();

  if (!data?.enabled) return null;

  if (data.consecutiveFailures === 0) {
    return <span className="text-sm text-muted-foreground">Jira aktiv</span>;
  }

  return (
    <p role="status" className="text-sm text-destructive">
      Jira nicht erreichbar: {data.lastError ?? 'unbekannter Fehler'}
    </p>
  );
}
