import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { DependencyEditor } from './DependencyEditor';

const save = vi.fn(async () => ({}));

vi.mock('@/api/specPlanApi', () => ({
  useSetDependencies: () => ({ mutateAsync: save, reset: vi.fn(), isPending: false, error: null }),
}));

const login = { id: 'r1', title: 'Login', requirementKey: 'k1', dependsOn: [] };
const logout = { id: 'r2', title: 'Logout', requirementKey: 'k2', dependsOn: ['k1'] };

beforeEach(() => save.mockClear());

describe('DependencyEditor', () => {
  it('lists only the other requirements and shows the current dependency as checked', async () => {
    render(<DependencyEditor vid="v1" requirement={logout} others={[login, logout]} />);
    await userEvent.click(screen.getByRole('button', { name: 'Abhängigkeiten' }));
    expect(screen.getByRole('checkbox', { name: 'Login' })).toBeChecked();
    expect(screen.queryByRole('checkbox', { name: 'Logout' })).not.toBeInTheDocument();
  });

  it('saves the selected requirement keys', async () => {
    render(<DependencyEditor vid="v1" requirement={login} others={[login, logout]} />);
    await userEvent.click(screen.getByRole('button', { name: 'Abhängigkeiten' }));
    await userEvent.click(screen.getByRole('checkbox', { name: 'Logout' }));
    await userEvent.click(screen.getByRole('button', { name: 'Abhängigkeiten speichern' }));
    expect(save).toHaveBeenCalledWith({ requirementId: 'r1', dependsOn: ['k2'] });
  });

  it('discards unsaved changes on cancel', async () => {
    render(<DependencyEditor vid="v1" requirement={logout} others={[login, logout]} />);
    await userEvent.click(screen.getByRole('button', { name: 'Abhängigkeiten' }));
    await userEvent.click(screen.getByRole('checkbox', { name: 'Login' }));
    await userEvent.click(screen.getByRole('button', { name: 'Abbrechen' }));
    await userEvent.click(screen.getByRole('button', { name: 'Abhängigkeiten' }));
    expect(screen.getByRole('checkbox', { name: 'Login' })).toBeChecked();
  });

  it('drops stored keys that are no longer selectable', async () => {
    const stale = { ...logout, dependsOn: ['k1', 'gone'] };
    render(<DependencyEditor vid="v1" requirement={stale} others={[login, stale]} />);
    await userEvent.click(screen.getByRole('button', { name: 'Abhängigkeiten' }));
    await userEvent.click(screen.getByRole('button', { name: 'Abhängigkeiten speichern' }));
    expect(save).toHaveBeenCalledWith({ requirementId: 'r2', dependsOn: ['k1'] });
  });
});
