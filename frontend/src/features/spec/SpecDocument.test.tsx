import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import type { SpecView } from '@/api/types';
import { SpecDocument } from './SpecDocument';

describe('SpecDocument', () => {
  it('zeigt Quellen je Anforderung und den Abschnitt Annahmen', () => {
    const spec = {
      why: 'w',
      what: 'x',
      designMd: '',
      requirements: [{ id: 'r1', title: 'Retry', text: 'Das System SHALL retry.', scenarios: [], sources: ['kb:abc'] }],
      assumptions: ['Timeout: offen'],
    } as unknown as SpecView;
    render(<SpecDocument spec={spec} />);
    expect(screen.getByText('Quellen: kb:abc')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Annahmen' })).toBeInTheDocument();
    expect(screen.getByText('Timeout: offen')).toBeInTheDocument();
  });
});
