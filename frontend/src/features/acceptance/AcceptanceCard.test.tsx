import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import { AcceptanceCard } from './AcceptanceCard';

const mockAcceptance = {
  id: 'accept-1',
  specVersionId: 'spec-1',
  personaId: 'sarah',
  role: 'QA',
  status: 'ACCEPTED',
  acceptedAt: new Date().toISOString(),
  retestReason: null,
  comment: 'All tests passed',
};

describe('AcceptanceCard Accessibility', () => {
  it('renders with semantic article role', () => {
    render(<AcceptanceCard acceptance={mockAcceptance} />);
    expect(screen.getByRole('article')).toBeInTheDocument();
  });

  it('displays status with accessible indicator', () => {
    render(<AcceptanceCard acceptance={mockAcceptance} />);
    const status = screen.queryByRole('status');
    expect(status).toBeInTheDocument();
  });

  it('has accessible heading element', () => {
    render(<AcceptanceCard acceptance={mockAcceptance} />);
    expect(screen.queryByRole('heading')).toBeInTheDocument();
  });

  it('displays comment text accessibly', () => {
    render(<AcceptanceCard acceptance={mockAcceptance} />);
    expect(screen.getByText('All tests passed')).toBeInTheDocument();
  });

  it('provides accessible persona identification', () => {
    render(<AcceptanceCard acceptance={mockAcceptance} />);
    const card = screen.getByRole('article');
    expect(card).toHaveTextContent('QA');
  });
});
