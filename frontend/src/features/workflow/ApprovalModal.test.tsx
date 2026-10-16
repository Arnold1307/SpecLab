import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApprovalModal } from './ApprovalModal';
import { workflowApi } from '@/api/workflowApi';

vi.mock('@/api/workflowApi', () => ({
  workflowApi: {
    recordApproval: vi.fn(),
  },
}));

function renderWithQuery(ui: React.ReactElement) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(<QueryClientProvider client={queryClient}>{ui}</QueryClientProvider>);
}

describe('ApprovalModal', () => {
  it('renders modal with feature title and stage description', () => {
    renderWithQuery(
      <ApprovalModal
        open={true}
        featureId="PROJ-347"
        featureTitle="Payment Retry"
        currentStageName="Proposal Review"
        onClose={vi.fn()}
      />
    );

    expect(screen.getByTestId('approval-modal')).toBeInTheDocument();
    expect(
      screen.getByText(/freigabe entscheiden: Payment Retry/i)
    ).toBeInTheDocument();
    expect(screen.getByText(/phase: Proposal Review/i)).toBeInTheDocument();
  });

  it('requires a comment when rejecting (Nachbessern)', async () => {
    renderWithQuery(
      <ApprovalModal
        open={true}
        featureId="PROJ-347"
        onClose={vi.fn()}
      />
    );

    // Select Nachbessern (REJECTED)
    const rejectBtn = screen.getByRole('button', { name: /nachbessern/i });
    fireEvent.click(rejectBtn);

    // Click submit without entering a comment
    const submitBtn = screen.getByRole('button', { name: /entscheidung übermitteln/i });
    fireEvent.click(submitBtn);

    expect(
      screen.getByText(/bitte gib eine begründung für die nachbesserung an/i)
    ).toBeInTheDocument();
    expect(workflowApi.recordApproval).not.toHaveBeenCalled();
  });

  it('submits approved decision successfully', async () => {
    (workflowApi.recordApproval as any).mockResolvedValueOnce({
      instanceId: 'inst-1',
      currentStage: 'proposal',
    });

    const onClose = vi.fn();
    const onSuccess = vi.fn();

    renderWithQuery(
      <ApprovalModal
        open={true}
        featureId="PROJ-347"
        onClose={onClose}
        onSuccess={onSuccess}
      />
    );

    const submitBtn = screen.getByRole('button', { name: /entscheidung übermitteln/i });
    fireEvent.click(submitBtn);

    await waitFor(() => {
      expect(workflowApi.recordApproval).toHaveBeenCalledWith('PROJ-347', {
        decision: 'APPROVED',
        comment: undefined,
      });
      expect(onSuccess).toHaveBeenCalledOnce();
      expect(onClose).toHaveBeenCalledOnce();
    });
  });

  it('submits rejected decision with comment', async () => {
    (workflowApi.recordApproval as any).mockResolvedValueOnce({
      instanceId: 'inst-1',
      currentStage: 'proposal',
    });

    const onClose = vi.fn();

    renderWithQuery(
      <ApprovalModal
        open={true}
        featureId="PROJ-347"
        onClose={onClose}
      />
    );

    // Select Nachbessern
    const rejectBtn = screen.getByRole('button', { name: /nachbessern/i });
    fireEvent.click(rejectBtn);

    // Enter comment
    const commentInput = screen.getByLabelText(/kommentar/i);
    fireEvent.change(commentInput, {
      target: { value: 'Security review needed for tokens' },
    });

    // Click submit
    const submitBtn = screen.getByRole('button', { name: /entscheidung übermitteln/i });
    fireEvent.click(submitBtn);

    await waitFor(() => {
      expect(workflowApi.recordApproval).toHaveBeenCalledWith('PROJ-347', {
        decision: 'REJECTED',
        comment: 'Security review needed for tokens',
      });
      expect(onClose).toHaveBeenCalledOnce();
    });
  });

  it('closes on cancel button click', () => {
    const onClose = vi.fn();
    renderWithQuery(
      <ApprovalModal
        open={true}
        featureId="PROJ-347"
        onClose={onClose}
      />
    );

    const cancelBtn = screen.getByRole('button', { name: /abbrechen/i });
    fireEvent.click(cancelBtn);

    expect(onClose).toHaveBeenCalledOnce();
  });
});
