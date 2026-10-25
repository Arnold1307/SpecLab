import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ProjectReleasedSpecs } from './VersionsPage';
import * as knowledgeApi from '@/api/knowledgeApi';

type ReleasedSpec = Awaited<ReturnType<typeof knowledgeApi.listReleasedSpecs>>[number];

function renderSpecs() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <ProjectReleasedSpecs projectId="proj-1" />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('ProjectReleasedSpecs', () => {
  afterEach(() => vi.restoreAllMocks());

  it('offers a retry when the release evidence cannot be loaded and shows it afterwards', async () => {
    const spec = {
      id: 'spec-1',
      title: 'Payment-Retry',
      mergeRequest: '!42',
      commitSha: 'abc1234',
      releaseId: null,
      specVersionId: null,
    } as unknown as ReleasedSpec;
    const list = vi.spyOn(knowledgeApi, 'listReleasedSpecs')
      .mockRejectedValueOnce(new Error('Versionsnachweise gerade nicht erreichbar.'))
      .mockResolvedValueOnce([spec]);

    renderSpecs();

    expect(await screen.findByRole('alert')).toHaveTextContent('Versionsnachweise gerade nicht erreichbar.');
    await userEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }));
    expect(await screen.findByText('Payment-Retry')).toBeInTheDocument();
    expect(list).toHaveBeenCalledTimes(2);
  });
});
