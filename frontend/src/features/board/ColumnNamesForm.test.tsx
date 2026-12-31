import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { ColumnNamesForm } from './ColumnNamesForm';

const rename = vi.hoisted(() => ({ mutateAsync: vi.fn() }));
vi.mock('@/api/stageLabelApi', () => ({ useRenameStageLabel: () => ({ mutateAsync: rename.mutateAsync, isPending: false }) }));

const columns = [
  { stage: 'DEV_TEST', defaultLabel: 'Dev-Test', label: 'Dev-Test' },
  { stage: 'DRAFT', defaultLabel: 'Entwurf', label: 'Idee' },
];

beforeEach(() => rename.mutateAsync.mockReset().mockResolvedValue(undefined));

test('speichert nur die geänderten Spalten', async () => {
  render(<ColumnNamesForm projectId="p-1" columns={columns} onDone={() => {}} />);
  await userEvent.clear(screen.getByLabelText('Standard: Dev-Test'));
  await userEvent.type(screen.getByLabelText('Standard: Dev-Test'), 'QA-Prüfung');
  await userEvent.click(screen.getByRole('button', { name: 'Speichern' }));
  expect(rename.mutateAsync).toHaveBeenCalledTimes(1);
  expect(rename.mutateAsync).toHaveBeenCalledWith({ stage: 'DEV_TEST', label: 'QA-Prüfung' });
});
