import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import TokensPage from './TokensPage';
import * as tokenApi from '@/api/tokenApi';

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
        scopes: ['work_items:read'],
        createdAt: '2026-10-18T10:00:00Z',
      },
    ]);

    vi.spyOn(tokenApi, 'createToken').mockResolvedValue({
      id: 'tok-2',
      name: 'New Token',
      prefix: 'slk_def456',
      creatorPersonaId: 'tom',
      scopes: ['work_items:read'],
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
    expect(screen.getByText('Neuen API-Token erstellen')).toBeInTheDocument();

    // Fill name and submit
    fireEvent.change(screen.getByLabelText('Token Name'), {
      target: { value: 'New Token' },
    });
    fireEvent.click(screen.getByText('Token generieren'));

    await waitFor(() => {
      expect(screen.getByText('Token erfolgreich erstellt!')).toBeInTheDocument();
      expect(
        screen.getByText('slk_0123456789abcdef0123456789abcdef0123456789abcdef'),
      ).toBeInTheDocument();
    });
  });
});
