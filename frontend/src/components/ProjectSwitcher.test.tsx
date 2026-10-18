import { describe, it, expect, vi } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { ProjectSwitcher } from './ProjectSwitcher';
import * as ProjectProviderModule from '@/app/ProjectProvider';

describe('ProjectSwitcher', () => {
  it('renders loading pulse when loading', () => {
    vi.spyOn(ProjectProviderModule, 'useProject').mockReturnValue({
      projects: [],
      activeProject: null,
      setActiveProjectId: vi.fn(),
      loading: true,
      refreshProjects: vi.fn(),
    });

    const { container } = render(<ProjectSwitcher />);
    expect(container.querySelector('.animate-pulse')).toBeInTheDocument();
  });

  it('renders select with accessible label and options when projects exist', () => {
    const setActiveProjectId = vi.fn();
    vi.spyOn(ProjectProviderModule, 'useProject').mockReturnValue({
      projects: [
        {
          id: 'proj-1',
          key: 'ALPHA',
          name: 'Alpha Project',
          defaultWorkflowTemplate: 'standard-approval',
          archived: false,
          createdAt: '',
          updatedAt: '',
        },
        {
          id: 'proj-2',
          key: 'BETA',
          name: 'Beta Project',
          defaultWorkflowTemplate: 'standard-approval',
          archived: false,
          createdAt: '',
          updatedAt: '',
        },
      ],
      activeProject: {
        id: 'proj-1',
        key: 'ALPHA',
        name: 'Alpha Project',
        defaultWorkflowTemplate: 'standard-approval',
        archived: false,
        createdAt: '',
        updatedAt: '',
      },
      setActiveProjectId,
      loading: false,
      refreshProjects: vi.fn(),
    });

    render(<ProjectSwitcher />);
    const select = screen.getByLabelText('Aktives Projekt auswählen');
    expect(select).toBeInTheDocument();
    expect(screen.getByText('ALPHA – Alpha Project')).toBeInTheDocument();
    expect(screen.getByText('BETA – Beta Project')).toBeInTheDocument();

    fireEvent.change(select, { target: { value: 'proj-2' } });
    expect(setActiveProjectId).toHaveBeenCalledWith('proj-2');
  });
});
