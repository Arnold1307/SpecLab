import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen, fireEvent, act } from '@testing-library/react';
import { MemoryRouter, Routes, Route, Outlet } from 'react-router';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import type { ReactNode } from 'react';
import { PersonaProvider } from '@/app/PersonaProvider';
import { ProjectProvider } from '@/app/ProjectProvider';
import { expectNoA11yViolations } from '@/__tests__/a11y';
import BoardPage from '@/pages/BoardPage';
import AcceptanceTab from '@/pages/workitem/AcceptanceTab';
import AcceptancesPage from '@/pages/AcceptancesPage';
import AskCodePage from '@/pages/AskCodePage';
import VersionsPage from '@/pages/VersionsPage';
import ReviewTab from '@/pages/workitem/ReviewTab';
import OverviewTab from '@/pages/workitem/OverviewTab';
import type { WorkItemView } from '@/api/types';

const PERSONAS = [
  { id: 'tom', name: 'Tom', role: 'DEV' as const, avatarColor: '#111111' },
  { id: 'lena', name: 'Lena', role: 'RE' as const, avatarColor: '#4f46e5' },
  { id: 'paul', name: 'Paul', role: 'PO' as const, avatarColor: '#059669' },
  { id: 'qa1', name: 'Quinn', role: 'QA' as const, avatarColor: '#d97706' },
];

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      'content-type': status >= 400 ? 'application/problem+json' : 'application/json',
    },
  });
}

function parseUrl(input: RequestInfo | URL) {
  const raw = input instanceof Request ? input.url : String(input);
  const u = new URL(raw, 'http://localhost');
  return { pathname: u.pathname, search: u.search, full: `${u.pathname}${u.search}` };
}

function stubApi(handler?: (pathname: string, method: string, search: string) => Response | undefined) {
  const calledUrls: string[] = [];

  vi.stubGlobal(
    'fetch',
    vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
      const { pathname, search, full } = parseUrl(input);
      const req = input instanceof Request ? input : undefined;
      const method = (req?.method ?? init?.method ?? 'GET').toUpperCase();
      calledUrls.push(full);

      // Default auth & persona endpoints
      if (pathname === '/api/auth/me') {
        return json({ personaId: 'tom', username: 'tom', admin: true });
      }
      if (pathname === '/api/personas') {
        return json(PERSONAS);
      }
      if (pathname === '/api/projects') {
        return json([{ id: 'proj-1', key: 'DEFAULT', name: 'Standardprojekt' }]);
      }

      const custom = handler?.(pathname, method, search);
      if (custom) return custom;

      return json({ title: 'Not mocked', detail: `${method} ${full}` }, 404);
    })
  );

  return calledUrls;
}

function renderWithHarness(
  ui: ReactNode,
  options: {
    item?: WorkItemView;
    route?: string;
  } = {}
) {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: {
        retry: false,
      },
    },
  });

  return render(
    <QueryClientProvider client={queryClient}>
      <PersonaProvider>
        <ProjectProvider>
          <MemoryRouter initialEntries={[options.route ?? '/']}>
            {options.item ? (
              <Routes>
                <Route path="/" element={<Outlet context={{ item: options.item }} />}>
                  <Route index element={ui} />
                </Route>
              </Routes>
            ) : (
              ui
            )}
          </MemoryRouter>
        </ProjectProvider>
      </PersonaProvider>
    </QueryClientProvider>
  );
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('SpecLab Stufe 3 Phase B: Frontend Truth & Accessibility Net', () => {
  it('1. BoardPage does NOT render "Mit JIRA abgeglichen vor 2 Min." and passes expectNoA11yViolations', async () => {
    stubApi((pathname) => {
      if (pathname === '/api/board') {
        return json({
          columns: [
            {
              stage: 'DRAFT',
              label: 'Entwurf',
              jiraStatus: 'Open',
              cards: [
                {
                  key: 'PROJ-100',
                  title: 'Echtes Entwurfs-Feature',
                  category: 'FEATURE',
                  stageHint: 'In Bearbeitung',
                  responsible: [{ id: 'tom', name: 'Tom', role: 'DEV', avatarColor: '#111111' }],
                },
              ],
            },
            {
              stage: 'APPROVAL',
              label: 'Freigabe',
              jiraStatus: 'In Review',
              cards: [],
            },
            {
              stage: 'IMPLEMENTATION',
              label: 'Umsetzung',
              jiraStatus: 'In Progress',
              cards: [],
            },
          ],
          counts: { all: 1, features: 1, incidents: 0 },
        });
      }
      return undefined;
    });

    const { container } = renderWithHarness(<BoardPage />);

    expect(await screen.findByText('Echtes Entwurfs-Feature')).toBeInTheDocument();

    // Truth check: Hardcoded "Mit JIRA abgeglichen vor 2 Min." must NOT be present
    expect(screen.queryByText(/Mit JIRA abgeglichen vor 2 Min/i)).not.toBeInTheDocument();

    // Accessibility net check
    await expectNoA11yViolations(container, 'BoardPage');
  });

  it('2. AcceptanceTab renders honest empty state when acceptances is empty, does NOT render fabricated pending card, and passes expectNoA11yViolations', async () => {
    const mockItem: WorkItemView = {
      id: '11111111-1111-1111-1111-111111111111',
      key: 'PROJ-101',
      title: 'Payment Retry Logic',
      stage: 'IN_ACCEPTANCE',
      ticketStatus: 'In Acceptance',
      description: 'Zahlungs-Retry Logik',
    };

    stubApi((pathname) => {
      if (pathname === '/api/work-items/PROJ-101/spec') {
        return json({
          id: '22222222-2222-2222-2222-222222222222',
          workItemKey: 'PROJ-101',
          versionNo: 1,
          status: 'APPROVED',
          why: 'Sichere Bezahlung',
          what: 'Retry-Strategie',
          requirements: [],
          scenarios: [],
        });
      }
      if (pathname === '/api/specs/22222222-2222-2222-2222-222222222222/acceptance') {
        return json([]);
      }
      return undefined;
    });

    const { container } = renderWithHarness(<AcceptanceTab />, { item: mockItem });

    // Honest empty state must be rendered
    expect(
      await screen.findByText('Noch keine Abnahme-Entscheidungen für diese Spec-Version protokolliert.')
    ).toBeInTheDocument();
    expect(screen.getByText('Keine Abnahmen')).toBeInTheDocument();

    // Truth check: No fabricated pending card
    expect(screen.queryByText(/pending-/i)).not.toBeInTheDocument();
    expect(container.innerHTML).not.toContain('pending-');

    // Action buttons remain accessible
    expect(await screen.findByRole('button', { name: /abnehmen/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /retest anfordern/i })).toBeInTheDocument();

    // Accessibility net check
    await expectNoA11yViolations(container, 'AcceptanceTab');
  });

  it('3. AcceptancesPage does NOT run N+1 queries across cards, displays candidates in left panel, loads spec & acceptances only for selected card, and passes expectNoA11yViolations', async () => {
    const calledUrls = stubApi((pathname) => {
      if (pathname === '/api/board') {
        return json({
          columns: [
            {
              stage: 'STAGING',
              label: 'Staging',
              jiraStatus: 'Staging',
              cards: [
                {
                  key: 'PROJ-201',
                  title: 'Checkout Flow',
                  category: 'FEATURE',
                  responsible: [],
                },
              ],
            },
            {
              stage: 'DEV_TEST',
              label: 'Dev-Test',
              jiraStatus: 'Testing',
              cards: [
                {
                  key: 'PROJ-202',
                  title: 'Invoice PDF Generation',
                  category: 'FEATURE',
                  responsible: [],
                },
              ],
            },
          ],
          counts: { all: 2, features: 2, incidents: 0 },
        });
      }
      if (pathname === '/api/inbox') {
        return json([]);
      }
      if (pathname === '/api/work-items/PROJ-201/spec') {
        return json({
          id: 'spec-201-id',
          workItemKey: 'PROJ-201',
          versionNo: 1,
          status: 'APPROVED',
          title: 'Checkout Spec',
        });
      }
      if (pathname === '/api/specs/spec-201-id/acceptance') {
        return json([]);
      }
      if (pathname === '/api/work-items/PROJ-202/spec') {
        return json({
          id: 'spec-202-id',
          workItemKey: 'PROJ-202',
          versionNo: 1,
          status: 'APPROVED',
          title: 'Invoice Spec',
        });
      }
      return undefined;
    });

    const { container } = renderWithHarness(<AcceptancesPage />);

    // Candidates in left panel
    expect(await screen.findByText('Kandidaten (2)')).toBeInTheDocument();
    expect(screen.getByText('PROJ-201')).toBeInTheDocument();
    expect(screen.getByText('PROJ-202')).toBeInTheDocument();

    // Active detail for PROJ-201 loaded
    expect(await screen.findByText(/Keine Abnahmen/i)).toBeInTheDocument();

    // Verify N+1 query elimination: PROJ-201 spec & acceptance were requested, but NOT PROJ-202 spec
    expect(calledUrls).toContain('/api/work-items/PROJ-201/spec');
    expect(calledUrls).toContain('/api/specs/spec-201-id/acceptance');
    expect(calledUrls.some((u) => u.includes('PROJ-202/spec'))).toBe(false);

    // Accessibility net check
    await expectNoA11yViolations(container, 'AcceptancesPage');
  });

  it('4. AskCodePage and VersionsPage do NOT hardcode PROJ-347 when board is empty, render honest empty states, and pass expectNoA11yViolations', async () => {
    stubApi((pathname) => {
      if (pathname === '/api/board') {
        return json({
          columns: [{ stage: 'DRAFT', label: 'Entwurf', jiraStatus: 'Open', cards: [] }],
          counts: { all: 0, features: 0, incidents: 0 },
        });
      }
      return undefined;
    });

    // 4a: AskCodePage
    const { container: askContainer, unmount: unmountAsk } = renderWithHarness(<AskCodePage />);
    await act(async () => {});
    expect(screen.queryByText('PROJ-347')).not.toBeInTheDocument();
    await expectNoA11yViolations(askContainer, 'AskCodePage');
    unmountAsk();

    // 4b: VersionsPage
    const { container: versionsContainer } = renderWithHarness(<VersionsPage />);
    expect(await screen.findByText('Keine Features auf dem Board gefunden.')).toBeInTheDocument();
    expect(screen.queryByText('PROJ-347')).not.toBeInTheDocument();
    await expectNoA11yViolations(versionsContainer, 'VersionsPage');
  });

  it('5. ReviewTab renders WorkflowStatus, opens ApprovalModal upon clicking "Freigabe entscheiden", and passes expectNoA11yViolations', async () => {
    const mockItem: WorkItemView = {
      id: '33333333-3333-3333-3333-333333333333',
      key: 'PROJ-301',
      title: 'Payment Retry Logic',
      stage: 'APPROVAL',
      ticketStatus: 'In Review',
      description: 'Zahlungs-Retry Logik',
    };

    const calledUrls = stubApi((pathname) => {
      if (pathname === '/api/work-items/PROJ-301/spec') {
        return json({
          id: 'spec-301-id',
          workItemKey: 'PROJ-301',
          versionNo: 1,
          status: 'IN_REVIEW',
          title: 'Payment Retry Spec',
          why: 'Robuste Bezahlungen',
          what: 'Automatische Wiederholung',
          openPoints: [],
          requirements: [
            {
              id: 'req-301',
              title: 'Maximal 3 Retries',
              text: 'Nach 3 Fehlversuchen abbrechen.',
              scenarios: [],
            },
          ],
        });
      }
      if (pathname === '/api/specs/spec-301-id/review') {
        return json({
          specStatus: 'IN_REVIEW',
          comments: [],
          previousChangeRequest: null,
        });
      }
      if (pathname === '/api/specs/spec-301-id/quality') {
        return json({
          overall: 'GREEN',
          checks: [],
        });
      }
      if (pathname === '/api/features/PROJ-301/workflow') {
        return json({
          instanceId: 'wf-inst-301',
          workItemId: '33333333-3333-3333-3333-333333333333',
          ticketKey: 'PROJ-301',
          title: 'Payment Retry Logic',
          templateKey: 'standard-approval',
          currentStage: 'proposal',
          stageEnteredAt: '2026-10-17T10:00:00Z',
          stages: [
            {
              id: 'proposal',
              name: 'Proposal Review',
              approvers: ['role:lead-engineer', 'role:product-owner'],
              requiredApprovals: 2,
            },
            {
              id: 'approved',
              name: 'Approved',
              approvers: [],
              requiredApprovals: 0,
            },
          ],
          gateStatus: {
            stageId: 'proposal',
            requiredApprovals: 2,
            approvalCount: 1,
            rejectionCount: 0,
            gateMet: false,
            paused: false,
            decisions: [
              {
                id: 'dec-1',
                workflowInstanceId: 'wf-inst-301',
                personaId: 'tom',
                decision: 'APPROVED',
                comment: 'Architektur passt.',
                decidedAt: '2026-10-17T10:15:00Z',
              },
            ],
          },
          latestDecisions: [
            {
              id: 'dec-1',
              workflowInstanceId: 'wf-inst-301',
              personaId: 'tom',
              decision: 'APPROVED',
              comment: 'Architektur passt.',
              decidedAt: '2026-10-17T10:15:00Z',
            },
          ],
          paused: false,
          blocked: false,
        });
      }
      return undefined;
    });

    const { container } = renderWithHarness(<ReviewTab />, { item: mockItem });

    // WorkflowStatus must be rendered
    expect(await screen.findByTestId('workflow-status')).toBeInTheDocument();
    expect(screen.getByText('standard-approval')).toBeInTheDocument();

    // Verify legacy approval write endpoint is NOT used
    expect(calledUrls.some((u) => u.includes('/approvals'))).toBe(false);

    // Clicking "Freigabe entscheiden" opens ApprovalModal
    const decideBtn = await screen.findByRole('button', { name: /freigabe entscheiden/i });
    await act(async () => {
      fireEvent.click(decideBtn);
    });

    expect(await screen.findByTestId('approval-modal')).toBeInTheDocument();
    expect(screen.getByText(/Freigabe entscheiden: Payment Retry Logic/i)).toBeInTheDocument();

    // Accessibility net check
    await expectNoA11yViolations(container, 'ReviewTab');
  });

  it('6. OverviewTab renders WorkflowStatus when workflow exists, and TemplateSelector when unassigned, and passes expectNoA11yViolations', async () => {
    // 6a: Workflow exists
    const mockItemWithWf: WorkItemView = {
      id: '44444444-4444-4444-4444-444444444444',
      key: 'PROJ-401',
      title: 'Search Filters',
      stage: 'APPROVAL',
      ticketStatus: 'In Review',
      description: 'Erweiterte Suchfilter',
    };

    stubApi((pathname) => {
      if (pathname === '/api/work-items/PROJ-401/timeline') {
        return json([]);
      }
      if (pathname === '/api/features/PROJ-401/workflow') {
        return json({
          instanceId: 'wf-inst-401',
          workItemId: '44444444-4444-4444-4444-444444444444',
          ticketKey: 'PROJ-401',
          title: 'Search Filters',
          templateKey: 'standard-approval',
          currentStage: 'proposal',
          stageEnteredAt: '2026-10-17T11:00:00Z',
          stages: [
            {
              id: 'proposal',
              name: 'Proposal Review',
              approvers: ['role:lead-engineer', 'role:product-owner'],
              requiredApprovals: 2,
            },
          ],
          gateStatus: {
            stageId: 'proposal',
            requiredApprovals: 2,
            approvalCount: 0,
            rejectionCount: 0,
            gateMet: false,
            paused: false,
            decisions: [],
          },
          latestDecisions: [],
          paused: false,
        });
      }
      return undefined;
    });

    const { container: wfContainer, unmount: unmountWf } = renderWithHarness(<OverviewTab />, {
      item: mockItemWithWf,
    });

    expect(await screen.findByTestId('workflow-status')).toBeInTheDocument();
    expect(screen.queryByTestId('start-workflow-section')).not.toBeInTheDocument();
    await expectNoA11yViolations(wfContainer, 'OverviewTab with active workflow');
    unmountWf();

    // 6b: Unassigned / No active workflow (404)
    const mockItemUnassigned: WorkItemView = {
      id: '55555555-5555-5555-5555-555555555555',
      key: 'PROJ-402',
      title: 'New Unassigned Feature',
      stage: 'DRAFT',
      ticketStatus: 'Open',
      description: 'Neues Feature ohne Workflow',
    };

    stubApi((pathname) => {
      if (pathname === '/api/work-items/PROJ-402/timeline') {
        return json([]);
      }
      if (pathname === '/api/features/PROJ-402/workflow') {
        return json({ status: 404, title: 'Not Found', detail: 'Kein Workflow aktiv' }, 404);
      }
      if (pathname === '/api/workflows/templates') {
        return json([
          {
            id: 'tpl-standard',
            templateKey: 'standard-approval',
            name: 'Standard-Freigabe',
            description: 'Standard 2-Augen-Freigabe',
            version: '1.0',
            definition: JSON.stringify({ stages: [{ id: 'draft' }, { id: 'proposal' }] }),
            createdAt: '2026-10-16T08:00:00Z',
            updatedAt: '2026-10-16T08:00:00Z',
          },
        ]);
      }
      return undefined;
    });

    const { container: unassignedContainer } = renderWithHarness(<OverviewTab />, {
      item: mockItemUnassigned,
    });

    expect(await screen.findByTestId('start-workflow-section')).toBeInTheDocument();
    expect(await screen.findByTestId('template-selector')).toBeInTheDocument();
    expect(screen.getByText('Standard-Freigabe')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /workflow starten/i })).toBeInTheDocument();

    await expectNoA11yViolations(unassignedContainer, 'OverviewTab unassigned');
  });
});
