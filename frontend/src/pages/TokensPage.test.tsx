import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import TokensPage from './TokensPage';
import * as tokenApi from '@/api/tokenApi';
import * as projectApi from '@/api/projectApi';

describe('TokensPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('renders tokens and handles create flow', async () => {
    vi.spyOn(tokenApi, 'listTokens').mockResolvedValue([
      {
        id: 'tok-1',
        name: 'CI Token',
        prefix: 'slk_abc123',
        creatorPersonaId: 'tom',
        scopes: ['spec:read'],
        createdAt: '2026-10-18T10:00:00Z',
      },
    ]);
    vi.spyOn(projectApi, 'listProjects').mockResolvedValue([
      {
        id: 'project-1',
        key: 'DEFAULT',
        name: 'Standardprojekt',
        defaultWorkflowTemplate: 'standard-approval',
        archived: false,
        createdAt: '2026-10-18T10:00:00Z',
        updatedAt: '2026-10-18T10:00:00Z',
      },
    ]);

    vi.spyOn(tokenApi, 'createToken').mockResolvedValue({
      id: 'tok-2',
      name: 'New Token',
      prefix: 'slk_def456',
      creatorPersonaId: 'tom',
      scopes: ['spec:read'],
      createdAt: '2026-10-18T11:00:00Z',
      token: 'slk_0123456789abcdef0123456789abcdef0123456789abcdef',
    });

    render(<TokensPage />);

    await waitFor(() => {
      expect(screen.getByText('CI Token')).toBeInTheDocument();
      expect(screen.getByText('slk_abc123…')).toBeInTheDocument();
    });

    // Click "Neuer Token"
    fireEvent.click(screen.getByText('Neuer Token'));
    await waitFor(() => expect(screen.getByText('Neuen API-Token erstellen')).toBeInTheDocument());

    // Fill name and submit
    fireEvent.change(screen.getByLabelText('Token Name'), {
      target: { value: 'New Token' },
    });
    fireEvent.click(screen.getByRole('checkbox', { name: /Lodestar-Ideen importieren/ }));
    fireEvent.change(screen.getByLabelText('Projekt (für projektgebundene Scopes)'), {
      target: { value: 'project-1' },
    });
    fireEvent.click(screen.getByText('Token generieren'));

    await waitFor(() => {
      expect(screen.getByText('Token erfolgreich erstellt!')).toBeInTheDocument();
      expect(
        screen.getByText('slk_0123456789abcdef0123456789abcdef0123456789abcdef'),
      ).toBeInTheDocument();
    });
    expect(tokenApi.createToken).toHaveBeenCalledWith(expect.objectContaining({
      projectId: 'project-1',
      scopes: expect.arrayContaining(['idea:import']),
    }));
  });
});
