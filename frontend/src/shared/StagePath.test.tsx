import { render, screen } from '@testing-library/react';
import { StagePath } from './StagePath';

test('markiert die aktuelle Stufe und die erledigten', () => {
  render(<StagePath stage="APPROVAL" />);
  const current = screen.getByText('Freigabe').closest('li')!;
  expect(current).toHaveAttribute('aria-current', 'step');
  expect(screen.getByText('Entwurf').closest('li')).toHaveTextContent('erledigt');
  expect(screen.getByRole('list', { name: 'Status' }).children).toHaveLength(6);
});
