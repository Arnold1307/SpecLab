import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { ProjectSwitcher } from './ProjectSwitcher';
import * as ProjectContextModule from '@/app/projectContext';

type Ctx = NonNullable<ReturnType<typeof ProjectContextModule.useProjectOptional>>;

const alpha = {
  id: 'proj-1', key: 'ALPHA', name: 'Alpha Project', defaultWorkflowTemplate: 'standard-approval',
  archived: false, createdAt: '', updatedAt: '', myRoles: ['DEV', 'PROJECT_ADMIN'] as const,
};
const beta = {
  id: 'proj-2', key: 'BETA', name: 'Beta Project', defaultWorkflowTemplate: 'standard-approval',
  archived: false, createdAt: '', updatedAt: '', myRoles: ['PO'] as const,
};

function mockContext(overrides: Partial<Ctx>) {
  vi.spyOn(ProjectContextModule, 'useProjectOptional').mockReturnValue({
    projects: [], activeProject: null, setActiveProjectId: vi.fn(), loading: false, error: null,
    refreshProjects: vi.fn(), ...overrides,
  } as Ctx);
}

describe('ProjectSwitcher', () => {
  afterEach(() => vi.restoreAllMocks());

  it('zeigt einen Platzhalter, solange die Projekte laden', () => {
    mockContext({ loading: true });
    const { container } = render(<ProjectSwitcher />);
    expect(container.querySelector('.animate-pulse')).toBeInTheDocument();
  });

  it('listet alle eigenen Projekte mit der jeweiligen Rolle und markiert das aktive', () => {
    mockContext({ projects: [alpha, beta] as never, activeProject: alpha as never });
    render(<ProjectSwitcher />);
    expect(screen.getByRole('button', { name: /ALPHA.*Alpha Project/ })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.getByRole('button', { name: /BETA.*Beta Project/ })).toHaveAttribute('aria-pressed', 'false');
    expect(screen.getByText('Deine Rolle: DEV · PROJECT_ADMIN')).toBeInTheDocument();
    expect(screen.getByText('Deine Rolle: PO')).toBeInTheDocument();
  });

  it('wechselt das Projekt beim Klick', () => {
    const setActiveProjectId = vi.fn();
    mockContext({ projects: [alpha, beta] as never, activeProject: alpha as never, setActiveProjectId });
    render(<ProjectSwitcher />);
    fireEvent.click(screen.getByRole('button', { name: /BETA.*Beta Project/ }));
    expect(setActiveProjectId).toHaveBeenCalledWith('proj-2');
  });

  it('sagt klar, wenn man in keinem Projekt ist', () => {
    mockContext({ projects: [] });
    render(<ProjectSwitcher />);
    expect(screen.getByText('Du bist noch in keinem Projekt.')).toBeInTheDocument();
  });
});
