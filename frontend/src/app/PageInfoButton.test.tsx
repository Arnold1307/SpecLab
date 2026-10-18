import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { PageInfoButton } from './PageInfoButton';
import { getPageInfo } from './pageInfo';

test('ordnet Routen der richtigen Beschreibung zu', () => {
  expect(getPageInfo('/board').title).toBe('Board');
  expect(getPageInfo('/items/PROJ-12/spec').title).toBe('Spec');
  expect(getPageInfo('/items/PROJ-12').title).toBe('Feature-Übersicht');
  expect(getPageInfo('/unbekannt').title).toBe('Seite');
});

test('„i“ öffnet ein Pop-up mit der Beschreibung der aktuellen Seite', async () => {
  render(
    <MemoryRouter initialEntries={['/board']}>
      <PageInfoButton />
    </MemoryRouter>,
  );
  await userEvent.click(screen.getByRole('button', { name: 'Info zu dieser Seite' }));
  expect(screen.getByRole('dialog')).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'Board' })).toBeInTheDocument();
  expect(screen.getByText('Wie geht die Seite?')).toBeInTheDocument();
});
