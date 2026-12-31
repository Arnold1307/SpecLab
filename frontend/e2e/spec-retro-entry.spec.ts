import { expect, test, type Page, type Request } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';

// Browser checks for the entry points on the Spec tab: /retro (start a retro) and the single ticket path.
// API responses are mocked; the backend behaviour is covered by RetroApiTest, WorkflowProposalApiTest and SpecApiTest.
const VID = '00000000-0000-0000-0000-0000000000a1';
const PROJECT = 'p1';
const item = { id: 'item', key: 'PROJ-347', title: 'SSO einführen', stage: 'DRAFT', ticketStatus: 'OPEN', projectId: PROJECT };
const approvedSpec = {
  id: VID,
  workItemKey: 'PROJ-347',
  versionNo: 2,
  status: 'APPROVED',
  why: 'Weil',
  what: 'Was',
  designMd: '',
  outdated: false,
  changesRequested: false,
  openPoints: [],
  versions: [{ id: VID, versionNo: 2, status: 'APPROVED' }],
  requirements: [{ id: 'r1', capability: 'core', title: 'Login', text: 'Der Benutzer meldet sich an.', scenarios: [], dependsOn: [] }],
  tasks: [],
};
const plan = {
  specVersionId: VID,
  items: [{ requirementKey: 'k1', title: 'Login', scenarioTitles: [], blockedBy: [], action: 'CREATE', ticketKey: null }],
};
const createdRetro = {
  id: 'r-new',
  createdAt: '2026-10-23T09:00:00Z',
  startedBy: 'tester',
  startedByName: 'Tester',
  model: 'claude',
  notes: [],
  findings: [],
};

async function fixtures(page: Page, roles: string[]) {
  await page.route('**/api/**', async route => {
    const path = new URL(route.request().url()).pathname;
    if (!path.startsWith('/api/')) { await route.continue(); return; }
    let body: unknown = {};
    if (path === '/api/auth/me') body = { personaId: 'tester', username: 'tester', admin: false, auditor: false };
    else if (path === '/api/personas') body = [{ id: 'tester', name: 'Tester', role: 'PO', avatarColor: '#333333' }];
    else if (path === '/api/projects') body = [];
    else if (path === `/api/projects/${PROJECT}`) body = { id: PROJECT, key: 'SPEC', name: 'Spec', myRoles: roles };
    else if (path === '/api/my-day') body = { tasks: [] };
    else if (path.startsWith('/api/sub-issues/')) body = { parent: null, children: [], total: 0, done: 0 };
    else if (path === '/api/integrations/jira/status') body = { enabled: false };
    else if (path === '/api/work-items/PROJ-347') body = item;
    else if (path === '/api/work-items/PROJ-347/spec') body = approvedSpec;
    else if (path === `/api/specs/${VID}/ticket-plan`) body = plan;
    else if (path === `/api/specs/${VID}/questions`) body = [];
    else if (path === '/api/ai/models') body = [{ provider: 'anthropic', model: 'claude-sonnet-5', label: 'Claude Sonnet 5', capabilities: [], isDefault: true }];
    else if (path.startsWith('/api/ai/models/selection/')) body = null;
    await route.fulfill({ json: body });
  });
}

test('product owner starts a retro from the spec tab and is pointed to the run', async ({ page }) => {
  await fixtures(page, ['PO']);
  let started: Request | undefined;
  await page.route('**/api/work-items/PROJ-347/retros', async route => {
    if (route.request().method() === 'POST') {
      started = route.request();
      await route.fulfill({ status: 201, json: createdRetro });
      return;
    }
    await route.fulfill({ json: [] });
  });

  await page.goto('/items/PROJ-347/spec');
  const region = page.getByRole('region', { name: 'Spec-Retro' });
  await expect(region).toBeVisible();
  await page.getByRole('button', { name: '/retro starten' }).click();

  await expect(page.getByRole('link', { name: 'Lauf im Retro-Tab ansehen →' })).toBeVisible();
  expect(started?.postDataJSON()).toEqual({ notes: [] });
  const violations = (await new AxeBuilder({ page }).include('section[aria-label="Spec-Retro"]').withTags(['wcag2a', 'wcag2aa', 'wcag21aa']).analyze()).violations;
  expect(violations.filter(v => v.impact === 'critical' || v.impact === 'serious')).toEqual([]);
});

test('viewer does not see the retro command', async ({ page }) => {
  await fixtures(page, ['VIEWER']);
  const membership = page.waitForResponse(`**/api/projects/${PROJECT}`);
  await page.goto('/items/PROJ-347/spec');
  await membership;
  await expect(page.getByRole('link', { name: '/ask · Diese Spec-Version fragen' })).toBeVisible();
  await expect(page.getByRole('region', { name: 'Spec-Retro' })).toHaveCount(0);
});

test('approved spec offers exactly one ticket path', async ({ page }) => {
  await fixtures(page, ['DEV']);
  await page.goto('/items/PROJ-347/spec');
  await expect(page.getByText('Tickets aus dieser Spec')).toBeVisible();
  await expect(page.getByRole('region', { name: 'Ticket-Ableitung' })).toHaveCount(0);
});
