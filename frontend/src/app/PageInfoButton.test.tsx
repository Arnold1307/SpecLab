import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { PageInfoButton } from './PageInfoButton';
import { getPageInfo } from './pageInfo';

test('ordnet Routen der richtigen Beschreibung zu', () => {
  expect(getPageInfo('/board').title).toBe('Board');
  expect(getPageInfo('/items/PROJ-12/spec').title).toBe('Spec');
  expect(getPageInfo('/items/PROJ-12').title).toBe('Feature-Übersicht');
  expect(getPageInfo('/wissen').title).toBe('Wissensbasis');
  expect(getPageInfo('/items/PROJ-12/retro').title).toBe('Rückblick');
  expect(getPageInfo('/login').title).toBe('Anmelden');
  expect(getPageInfo('/unbekannt').title).toBe('Seite nicht gefunden');
});

test('„?“ öffnet eine zugängliche Hilfe mit sichtbarem Schließen', async () => {
  render(
    <MemoryRouter initialEntries={['/board']}>
      <PageInfoButton />
    </MemoryRouter>,
  );
  const trigger = screen.getByRole('button', { name: 'Hilfe zu dieser Seite' });
  await userEvent.click(trigger);
  expect(screen.getByRole('dialog')).toHaveAccessibleName('Board');
  expect(screen.getByRole('heading', { name: 'Board' })).toBeInTheDocument();
  expect(screen.getByText('Wie geht die Seite?')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Schließen' })).toBeVisible();
  await userEvent.keyboard('{Escape}');
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  expect(trigger).toHaveFocus();
});
