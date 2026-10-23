import { describe, it, expect, vi, beforeEach } from 'vitest';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { RetroCommand } from './RetroCommand';

let mockRoles: string[] = [];
let mockAdmin = false;
let mockSpec: { versions: Array<{ status: string }> } | undefined = { versions: [{ status: 'APPROVED' }] };
const mutate = vi.fn();

vi.mock('@/api/hooks', () => ({
  useSpec: () => ({ data: mockSpec }),
}));

vi.mock('@/api/retroApi', () => ({
  useStartRetro: () => ({ mutate, isPending: false, isSuccess: false, isError: false }),
}));

vi.mock('@/api/aiModels', () => ({
  useModelSelectionPending: () => false,
}));

vi.mock('@/api/projectApi', () => ({
  getProject: async () => ({ myRoles: mockRoles }),
}));

vi.mock('@/app/PersonaProvider', () => ({
  usePersona: () => ({ admin: mockAdmin }),
}));

vi.mock('@/features/ai/ModelSelector', () => ({
  ModelSelector: ({ purpose }: { purpose: string }) => <p>Modellwahl {purpose}</p>,
}));

function renderCommand() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <RetroCommand workItemKey="PROJ-347" projectId="p1" />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  mutate.mockReset();
  mockRoles = [];
  mockAdmin = false;
  mockSpec = { versions: [{ status: 'APPROVED' }] };
});

describe('RetroCommand', () => {
  it('is not rendered before the membership answer arrives', () => {
    mockRoles = ['PO'];
    renderCommand();
    // The membership query has not resolved yet: no flash of the command for people who may not start a retro.
    expect(screen.queryByRole('region', { name: 'Spec-Retro' })).toBeNull();
  });

  it('is hidden for a viewer', async () => {
    mockRoles = ['VIEWER'];
    renderCommand();
    await waitFor(() => expect(screen.queryByRole('region', { name: 'Spec-Retro' })).toBeNull());
  });

  it('is enabled for a product owner and starts a retro without notes', async () => {
    mockRoles = ['PO'];
    renderCommand();
    const button = await screen.findByRole('button', { name: '/retro starten' });
    await waitFor(() => expect(button).toBeEnabled());
    await userEvent.click(button);
    expect(mutate).toHaveBeenCalledWith({ notes: [] });
  });

  it('is enabled for a project admin, who the backend also admits to every role check', async () => {
    mockRoles = ['PROJECT_ADMIN'];
    renderCommand();
    const button = await screen.findByRole('button', { name: '/retro starten' });
    await waitFor(() => expect(button).toBeEnabled());
  });

  it('stays disabled without an approved spec version', async () => {
    mockRoles = ['PO'];
    mockSpec = { versions: [{ status: 'DRAFT' }] };
    renderCommand();
    const button = await screen.findByRole('button', { name: '/retro starten' });
    await waitFor(() => expect(button).toBeDisabled());
  });
});
