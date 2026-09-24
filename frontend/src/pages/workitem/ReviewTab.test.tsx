import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import ReviewTab from './ReviewTab';

const decide = vi.fn(async () => ({}));
let role = 'DEV';
let review: Record<string, unknown>;

vi.mock('./WorkItemLayout', () => ({
  useItemContext: () => ({ item: { key: 'PROJ-347', stage: 'APPROVAL' } }),
}));
vi.mock('@/app/PersonaProvider', () => ({
  usePersona: () => ({
    persona: {
      id: role === 'DEV' ? 'tom' : 'sara',
      name: role === 'DEV' ? 'Tom' : 'Sara',
      role,
      avatarColor: '#000',
    },
  }),
}));
vi.mock('@/api/hooks', () => ({
  useSpec: () => ({
    data: {
      id: 'v1',
      status: 'IN_REVIEW',
      versionNo: 1,
      why: 'w',
      what: 'w',
      designMd: '',
      openPoints: [],
      versions: [],
      tasks: [],
      requirements: [{ id: 'r1', capability: 'p', title: 'Retry', text: 'SHALL', scenarios: [] }],
    },
  }),
  useReview: () => ({ data: review }),
  useQuality: () => ({ data: { overall: 'GREEN', checks: [] } }),
  useComment: () => ({ mutateAsync: vi.fn() }),
  useResolveComment: () => ({ mutateAsync: vi.fn() }),
  useDecide: () => ({ mutateAsync: decide, isPending: false }),
}));

beforeEach(() => {
  decide.mockClear();
  review = {
    specVersionId: 'v1',
    specStatus: 'IN_REVIEW',
    missingRoles: ['DEV'],
    comments: [],
    approvals: [
      {
        personaId: 'lena',
        personaName: 'Lena',
        role: 'RE',
        verdict: 'APPROVED',
        at: new Date().toISOString(),
      },
    ],
  };
});

test('Dev sieht Freigabe-Knöpfe und kann freigeben', async () => {
  role = 'DEV';
  render(
    <MemoryRouter>
      <ReviewTab />
    </MemoryRouter>
  );
  expect(screen.getByRole('region', { name: 'Freigabe' })).toHaveTextContent('RE: Lena hat freigegeben');
  await userEvent.click(screen.getByRole('button', { name: 'Freigeben' }));
  expect(decide).toHaveBeenCalledWith({ verdict: 'APPROVED' });
});

test('Änderungen anfordern verlangt einen Kommentar', async () => {
  role = 'DEV';
  render(
    <MemoryRouter>
      <ReviewTab />
    </MemoryRouter>
  );
  await userEvent.click(screen.getByRole('button', { name: 'Änderungen anfordern' }));
  const send = screen.getByRole('button', { name: 'Änderungen anfordern senden' });
  expect(send).toBeDisabled();
  await userEvent.type(screen.getByLabelText('Was soll geändert werden?'), 'Retry-Grenze fehlt');
  await userEvent.click(send);
  expect(decide).toHaveBeenCalledWith({ verdict: 'CHANGES_REQUESTED', comment: 'Retry-Grenze fehlt' });
});

test('QA sieht keine Knöpfe, sondern einen Hinweis', () => {
  role = 'QA';
  render(
    <MemoryRouter>
      <ReviewTab />
    </MemoryRouter>
  );
  expect(screen.queryByRole('button', { name: 'Freigeben' })).not.toBeInTheDocument();
  expect(screen.getByText('Freigeben können RE und Dev.')).toBeInTheDocument();
});

test('zeigt Erfolg nach Freigabe', () => {
  review = { ...review, specStatus: 'APPROVED', missingRoles: [] };
  render(
    <MemoryRouter>
      <ReviewTab />
    </MemoryRouter>
  );
  expect(screen.getByRole('status')).toHaveTextContent(
    'Freigegeben. Die Karte ist jetzt in „Umsetzung“, JIRA steht auf „In Progress“.'
  );
});
