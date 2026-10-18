import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { Sidebar } from './Sidebar';

test('Seitenleiste zeigt Arbeiten und Wissen ohne Befehlsfelder', () => {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter><Sidebar approvals={2} /></MemoryRouter>
    </QueryClientProvider>,
  );
  expect(screen.getByRole('navigation', { name: 'Hauptnavigation' })).toBeInTheDocument();
  expect(screen.getByText('Arbeiten')).toBeInTheDocument();
  expect(screen.getByText('Wissen')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Wissensbasis' })).toHaveAttribute('href', '/wissen');
  expect(screen.getByRole('link', { name: /Freigaben, 2 offen/ })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: /Neu anlegen/ })).toHaveAttribute('href', '/neu/feature');
  expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
});
