import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { QualityLight } from './QualityLight';

describe('QualityLight', () => {
  it('renders completeness findings from the API with their explanation', () => {
    render(<QualityLight report={{
      overall: 'RED',
      checks: [{
        code: 'COMPLETENESS', label: 'Vollständigkeit', level: 'RED',
        reason: 'Die Spec enthält noch keine Anforderungen.',
      }],
    }} />);

    expect(screen.getByRole('region', { name: 'Qualitätsampel' })).toBeInTheDocument();
    expect(screen.getByText('Vollständigkeit:')).toBeInTheDocument();
    expect(screen.getByText('Die Spec enthält noch keine Anforderungen.')).toBeInTheDocument();
  });
});
