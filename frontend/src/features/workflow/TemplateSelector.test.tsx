import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { TemplateSelector } from './TemplateSelector';
import { workflowApi } from '@/api/workflowApi';

const mockTemplates = [
  {
    id: 't-1',
    templateKey: 'standard-approval',
    name: 'Standard Approval',
    version: '1.0',
    definition: JSON.stringify({
      stages: [{ id: 's1' }, { id: 's2' }, { id: 's3' }, { id: 's4' }],
    }),
    createdAt: '2026-10-16T10:00:00Z',
  },
  {
    id: 't-2',
    templateKey: 'fast-track',
    name: 'Fast Track',
    version: '1.0',
    definition: JSON.stringify({
      stages: [{ id: 's1' }, { id: 's2' }],
    }),
    createdAt: '2026-10-16T10:00:00Z',
  },
];

vi.mock('@/api/workflowApi', () => ({
  workflowApi: {
    getTemplates: vi.fn(),
    cloneTemplate: vi.fn(),
  },
}));

function renderWithQuery(ui: React.ReactElement) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(<QueryClientProvider client={queryClient}>{ui}</QueryClientProvider>);
}

describe('TemplateSelector', () => {
  beforeEach(() => {
    (workflowApi.getTemplates as any).mockResolvedValue(mockTemplates);
  });

  it('renders template options with name and stage count', async () => {
    renderWithQuery(<TemplateSelector onSelectTemplate={vi.fn()} />);

    expect(await screen.findByText('Standard Approval')).toBeInTheDocument();
    expect(screen.getByText('Fast Track')).toBeInTheDocument();
    expect(screen.getByText(/4 phasen/i)).toBeInTheDocument();
    expect(screen.getByText(/2 phasen/i)).toBeInTheDocument();
  });

  it('selects template on click', async () => {
    const onSelect = vi.fn();
    renderWithQuery(<TemplateSelector onSelectTemplate={onSelect} />);

    const standardCard = await screen.findByText('Standard Approval');
    fireEvent.click(standardCard);

    expect(onSelect).toHaveBeenCalledWith('standard-approval');
  });

  it('opens clone dialog and submits clone mutation', async () => {
    const clonedTemplate = {
      id: 't-custom',
      templateKey: 'standard-approval-custom',
      name: 'Standard Approval (Kopie)',
      version: '1.0',
      definition: mockTemplates[0].definition,
      createdAt: '2026-10-16T10:00:00Z',
    };
    (workflowApi.cloneTemplate as any).mockResolvedValueOnce(clonedTemplate);

    const onSelect = vi.fn();
    renderWithQuery(<TemplateSelector onSelectTemplate={onSelect} />);

    const cloneButtons = await screen.findAllByRole('button', { name: /duplizieren/i });
    fireEvent.click(cloneButtons[0]);

    expect(screen.getByTestId('clone-template-dialog')).toBeInTheDocument();
    expect(screen.getByDisplayValue('Standard Approval (Kopie)')).toBeInTheDocument();

    const createBtn = screen.getByRole('button', { name: /vorlage erstellen/i });
    fireEvent.click(createBtn);

    await waitFor(() => {
      expect(workflowApi.cloneTemplate).toHaveBeenCalledWith('t-1', {
        newTemplateKey: 'standard-approval-custom',
        newKey: 'standard-approval-custom',
        newName: 'Standard Approval (Kopie)',
        newVersion: '1.0',
      });
      expect(onSelect).toHaveBeenCalledWith('standard-approval-custom');
    });
  });
});
