import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import WorkshopTab from './WorkshopTab';

const run = vi.fn(async () => ({}));
let session: Record<string, unknown>;

vi.mock('./WorkItemLayout', () => ({
  useItemContext: () => ({ item: { key: 'PROJ-347', title: 'Payment-Retry', stage: 'DRAFT' } }),
}));
vi.mock('@/api/useEventStream', () => ({
  useEventStream: () => ({ run, status: 'KI denkt nach …', running: false, error: null }),
}));
vi.mock('@/api/hooks', () => ({
  useStartWorkshop: () => ({ mutate: vi.fn(), data: { id: 's1' } }),
  useSession: () => ({ data: session, refetch: vi.fn() }),
  useChangeStep: () => ({ mutateAsync: vi.fn(async () => ({})) }),
  useEditDecision: () => ({ mutateAsync: vi.fn() }),
}));

beforeEach(() => {
  run.mockClear();
  session = {
    id: 's1',
    workItemKey: 'PROJ-347',
    step: 'UNDERSTAND',
    questionCount: 1,
    areasDone: [],
    readyForNextStep: false,
    pendingQuestionId: 'q1',
    decisions: [
      { id: 'd1', topic: 'Zahlungsanbieter', text: 'Stripe und PayPal', status: 'DECIDED' },
      { id: 'd2', topic: 'Doppelbestellung?', text: 'Doppelbestellung?', status: 'OPEN' },
    ],
    messages: [
      {
        id: 'q1',
        seq: 1,
        step: 'UNDERSTAND',
        sender: 'AI',
        content: 'Welche Zahlungsanbieter?',
        choices: ['Stripe', 'PayPal'],
        sources: ['openwiki/payment.md@a3f9c2'],
        answered: false,
        createdAt: new Date().toISOString(),
      },
    ],
  };
});

const renderTab = () =>
  render(
    <MemoryRouter>
      <WorkshopTab />
    </MemoryRouter>
  );

test('zeigt Frage, Quelle, Entscheidungen und offene Punkte', () => {
  renderTab();
  expect(screen.getAllByText('Welche Zahlungsanbieter?').length).toBeGreaterThan(0);
  expect(screen.getByText(/payment\.md/)).toBeInTheDocument();
  expect(screen.getByRole('region', { name: 'Deine Spec entsteht' })).toHaveTextContent('Stripe und PayPal');
  expect(screen.getByRole('region', { name: 'Deine Spec entsteht' })).toHaveTextContent('Doppelbestellung?');
  expect(screen.getByRole('status')).toHaveTextContent('KI denkt nach …');
});

test('Antwortknopf schickt die Antwort an die offene Frage', async () => {
  renderTab();
  await userEvent.click(screen.getByRole('button', { name: 'Stripe' }));
  expect(run).toHaveBeenCalledWith('/api/workshops/s1/answers', { questionId: 'q1', text: 'Stripe' });
});

test('Freitext über 2000 Zeichen sperrt Senden', async () => {
  renderTab();
  const box = screen.getByLabelText('Eigene Antwort');
  await userEvent.click(box);
  await userEvent.paste('x'.repeat(2001));
  expect(screen.getByRole('button', { name: 'Antwort senden' })).toBeDisabled();
  expect(screen.getByText('2001 / 2000')).toBeInTheDocument();
});

test('Schritt ② zeigt geprüfte Bereiche', () => {
  session = { ...session, step: 'CHALLENGE', areasDone: ['RANDFAELLE', 'FEHLERPFADE'] };
  renderTab();
  expect(screen.getByText('Geprüft: 2 von 6 Bereichen')).toBeInTheDocument();
});
