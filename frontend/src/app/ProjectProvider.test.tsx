import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ProjectProvider } from './ProjectProvider';
import { ProjectSwitcher } from '@/components/ProjectSwitcher';
import { listProjects } from '@/api/projectApi';

vi.mock('@/api/projectApi', () => ({ listProjects: vi.fn() }));

const mockedListProjects = vi.mocked(listProjects);

describe('ProjectProvider', () => {
  beforeEach(() => {
    mockedListProjects.mockReset();
    localStorage.clear();
  });

  it('shows a retry action when project loading fails and clears the error after retry', async () => {
    mockedListProjects.mockRejectedValueOnce(new Error('network down'));
    mockedListProjects.mockResolvedValueOnce([]);

    render(
      <ProjectProvider>
        <ProjectSwitcher />
      </ProjectProvider>,
    );

    expect(await screen.findByRole('alert')).toHaveTextContent('Projekte konnten nicht geladen werden');
    await userEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }));

    await waitFor(() => expect(mockedListProjects).toHaveBeenCalledTimes(2));
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });
});
