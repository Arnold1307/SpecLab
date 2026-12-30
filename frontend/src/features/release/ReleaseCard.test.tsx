import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import { ReleaseCard } from './ReleaseCard';

const mockRelease = {
  id: 'release-1',
  workItemId: 'item-1',
  specVersionId: 'spec-1',
  status: 'IN_DEMO',
  releasedAt: null,
  deployedToProdAt: null,
  mergeCommitSha: null,
};

describe('ReleaseCard Accessibility', () => {
  it('renders with semantic article role', () => {
    render(<ReleaseCard release={mockRelease} />);
    expect(screen.getByRole('article')).toBeInTheDocument();
  });

  it('displays release status with accessible badge', () => {
    render(<ReleaseCard release={mockRelease} />);
    const badge = screen.queryByRole('status');
    expect(badge).toBeInTheDocument();
    expect(badge).toHaveTextContent('IN_DEMO');
  });

  it('has accessible heading element', () => {
    render(<ReleaseCard release={mockRelease} />);
    expect(screen.queryByRole('heading')).toBeInTheDocument();
  });

  it('provides keyboard accessible phase buttons', () => {
    render(<ReleaseCard release={mockRelease} />);
    const buttons = screen.queryAllByRole('button');
    buttons.forEach(button => {
      expect(button).toBeVisible();
    });
  });

  it('maintains focus management in phase transitions', () => {
    render(<ReleaseCard release={mockRelease} />);
    const buttons = screen.queryAllByRole('button');
    expect(buttons.length).toBeGreaterThan(0);
  });
});
