import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import DemoPage from './DemoPage';

const reset = vi.fn(async () => undefined);
vi.mock('@/api/hooks', () => ({
  useDemoStatus: () => ({
    data: {
      ai: { provider: 'scripted', model: 'skript', scripted: true },
      recentCalls: [{ purpose: 'WORKSHOP_UNDERSTAND', status: 'OK', latencyMs: 12, at: new Date().toISOString() }],
    },
  }),
  useResetDemo: () => ({ mutateAsync: reset, isPending: false }),
}));

test('zeigt KI-Status und setzt erst nach Bestätigung zurück', async () => {
  render(<DemoPage />);
  expect(screen.getByText(/Skript-Modus/)).toBeInTheDocument();
  expect(screen.getByRole('table')).toHaveTextContent('WORKSHOP_UNDERSTAND');
  await userEvent.click(screen.getByRole('button', { name: 'Demo zurücksetzen' }));
  expect(reset).not.toHaveBeenCalled();
  await userEvent.click(screen.getByRole('button', { name: 'Ja, alles zurücksetzen' }));
  expect(reset).toHaveBeenCalled();
});
