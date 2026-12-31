import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { Sidebar } from './Sidebar';
import { PersonaContext } from './personaContext';
import { ProjectContext } from './projectContext';

test('Seitenleiste zeigt Arbeiten und Wissen ohne Befehlsfelder', () => {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter><Sidebar approvals={2} /></MemoryRouter>
    </QueryClientProvider>,
  );
  expect(screen.getByRole('navigation', { name: 'Hauptnavigation' })).toBeInTheDocument();
  expect(screen.getByText('Arbeiten')).toBeInTheDocument();
  expect(screen.getByText('Wissen')).toBeInTheDocument();
  expect(screen.getByText('Projekt')).toBeInTheDocument();
  expect(screen.queryByText('Verwaltung')).not.toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Wissensbasis' })).toHaveAttribute('href', '/wissen');
  expect(screen.getByRole('link', { name: /Freigaben, 2 offen/ })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: /Neu anlegen/ })).toHaveAttribute('href', '/neu/feature');
  expect(screen.getByRole('link', { name: 'Trends, geplant' })).toHaveAttribute('href', '/trends');
  expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
});

test('gruppiert Verwaltungsfunktionen nur für berechtigte Rollen', () => {
  const persona = { status: 'authenticated' as const, personaId: 'admin', username: 'Admin', admin: true, auditor: false, persona: undefined, login: async () => {}, logout: async () => {} };
  render(
    <QueryClientProvider client={new QueryClient()}>
      <PersonaContext.Provider value={persona}>
        <MemoryRouter><Sidebar approvals={0} /></MemoryRouter>
      </PersonaContext.Provider>
    </QueryClientProvider>,
  );
  expect(screen.getByText('Verwaltung')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Konten' })).toHaveAttribute('href', '/admin/users');
  expect(screen.getByRole('link', { name: 'Audit-Log' })).toHaveAttribute('href', '/audit');
});

test('zeigt Auditoren das Audit-Log, aber keine Admin-Funktionen', () => {
  const persona = { status: 'authenticated' as const, personaId: 'auditor', username: 'Audit', admin: false, auditor: true, persona: undefined, login: async () => {}, logout: async () => {} };
  render(
    <QueryClientProvider client={new QueryClient()}>
      <PersonaContext.Provider value={persona}>
        <MemoryRouter><Sidebar approvals={0} /></MemoryRouter>
      </PersonaContext.Provider>
    </QueryClientProvider>,
  );
  expect(screen.getByRole('link', { name: 'Audit-Log' })).toHaveAttribute('href', '/audit');
  expect(screen.queryByRole('link', { name: 'Konten' })).not.toBeInTheDocument();
  expect(screen.queryByRole('link', { name: 'Einstellungen' })).not.toBeInTheDocument();
});

test.each([
  ['QA', '/abnahmen'],
  ['PO', '/freigaben'],
  ['DEV', '/board'],
  ['RE', '/posteingang'],
  ['BA', '/posteingang'],
] as const)('priorisiert die Arbeitsnavigation für %s, ohne Ziele zu entfernen', (role, first) => {
  const persona = { status: 'authenticated' as const, personaId: 'user', username: 'User', admin: false, auditor: false, persona: { id: 'user', name: 'User', role, avatarColor: '#333' }, login: async () => {}, logout: async () => {} };
  render(
    <QueryClientProvider client={new QueryClient()}>
      <PersonaContext.Provider value={persona}>
        <MemoryRouter><Sidebar approvals={0} /></MemoryRouter>
      </PersonaContext.Provider>
    </QueryClientProvider>,
  );
  const links = screen.getByRole('navigation', { name: 'Hauptnavigation' }).querySelectorAll('a');
  expect(links[2]).toHaveAttribute('href', first);
  expect(screen.getByRole('link', { name: 'Board' })).toHaveAttribute('href', '/board');
  expect(screen.getByRole('link', { name: 'Abnahmen' })).toHaveAttribute('href', '/abnahmen');
});

test('richtet die Reihenfolge nach dem aktiven Projekt statt der Persona aus', () => {
  const persona = { status: 'authenticated' as const, personaId: 'user', username: 'User', admin: false, auditor: false, persona: { id: 'user', name: 'User', role: 'DEV' as const, avatarColor: '#333' }, login: async () => {}, logout: async () => {} };
  const project = { id: 'p', key: 'P', name: 'Projekt', defaultWorkflowTemplate: 'standard', archived: false, createdAt: '', updatedAt: '', myRoles: ['QA' as const] };
  const context = { projects: [project], activeProject: project, setActiveProjectId: () => {}, loading: false, error: null, refreshProjects: async () => {} };
  render(
    <QueryClientProvider client={new QueryClient()}>
      <PersonaContext.Provider value={persona}>
        <ProjectContext.Provider value={context}>
          <MemoryRouter><Sidebar approvals={0} /></MemoryRouter>
        </ProjectContext.Provider>
      </PersonaContext.Provider>
    </QueryClientProvider>,
  );
  const links = screen.getByRole('navigation', { name: 'Hauptnavigation' }).querySelectorAll('a');
  expect(links[2]).toHaveAttribute('href', '/abnahmen');
});
