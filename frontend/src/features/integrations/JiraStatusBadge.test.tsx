import { describe, it, expect, vi, afterEach } from 'vitest';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import { JiraStatusBadge } from './JiraStatusBadge';
import type { JiraLinkStatus } from '@/api/jiraStatus';

const healthy: JiraLinkStatus = {
  enabled: true,
  lastSuccessAt: '2026-10-18T09:00:00Z',
  lastErrorAt: null,
  lastError: null,
  consecutiveFailures: 0,
  nextAttemptAt: null,
};

function renderWithStatus(status: JiraLinkStatus | 'error') {
  vi.stubGlobal(
    'fetch',
    vi.fn(async () =>
      status === 'error'
        ? new Response('{}', { status: 401 })
        : new Response(JSON.stringify(status), { status: 200 }),
    ),
  );
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <JiraStatusBadge />
    </QueryClientProvider>,
  );
}

describe('JiraStatusBadge', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('renders nothing while Jira is disabled', async () => {
    const { container } = renderWithStatus({ ...healthy, enabled: false });

    await new Promise((r) => setTimeout(r, 0));
    expect(container).toBeEmptyDOMElement();
  });

  it('shows the link as active when there are no failures', async () => {
    renderWithStatus(healthy);

    expect(await screen.findByText('Jira aktiv')).toBeInTheDocument();
  });

  it('announces an outage with the readable reason', async () => {
    renderWithStatus({
      ...healthy,
      consecutiveFailures: 3,
      lastError: 'Jira antwortet mit HTTP 401',
      lastErrorAt: '2026-10-18T10:00:00Z',
    });

    const alert = await screen.findByRole('status');
    expect(alert).toHaveTextContent('Jira nicht erreichbar: Jira antwortet mit HTTP 401');
  });

  it('reports a failed status write even while the poll succeeds', async () => {
    renderWithStatus({
      ...healthy,
      consecutiveFailures: 0,
      lastError: 'Jira antwortet mit HTTP 401',
      lastErrorAt: '2026-10-18T10:00:00Z',
    });

    expect(await screen.findByRole('status')).toHaveTextContent('Jira antwortet mit HTTP 401');
  });

  it('renders nothing when the status cannot be loaded, for example when signed out', async () => {
    const { container } = renderWithStatus('error');

    await new Promise((r) => setTimeout(r, 0));
    expect(container).toBeEmptyDOMElement();
  });
});
