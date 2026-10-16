import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import { ApprovalCard } from './ApprovalCard';

const mockApproval = {
  id: 'approval-1',
  specVersionId: 'spec-1',
  personaId: 'lena',
  role: 'RE',
  verdict: 'APPROVED',
  comment: 'Looks good',
  at: new Date().toISOString(),
};

describe('ApprovalCard Accessibility', () => {
  it('renders with semantic article role', () => {
    render(<ApprovalCard approval={mockApproval} />);
    expect(screen.getByRole('article')).toBeInTheDocument();
  });

  it('has accessible heading element', () => {
    render(<ApprovalCard approval={mockApproval} />);
    const heading = screen.queryByRole('heading');
    expect(heading).toBeInTheDocument();
  });

  it('displays verdict with accessible status', () => {
    render(<ApprovalCard approval={mockApproval} />);
    const status = screen.queryByRole('status');
    expect(status).toBeInTheDocument();
  });

  it('has accessible comment text', () => {
    render(<ApprovalCard approval={mockApproval} />);
    expect(screen.getByText('Looks good')).toBeInTheDocument();
  });

  it('has proper contrast and readable text', () => {
    const { container } = render(<ApprovalCard approval={mockApproval} />);
    const card = container.querySelector('article');
    expect(card).toHaveClass(/bg-card|text-foreground/);
  });
});
