import { expect, test, type Page } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';

// Isolated browser checks for the approved-spec screens (Ticket-Vorschau und Rückfragen). API responses are mocked;
// the backend behaviour is covered by TicketCreationServiceTest and SpecQuestionApiTest.
const VID = '00000000-0000-0000-0000-0000000000a1';
const item = { id: 'item', key: 'PROJ-347', title: 'SSO einführen', stage: 'DRAFT', ticketStatus: 'OPEN' };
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
  requirements: [
    { id: 'r1', capability: 'core', title: 'Login', text: 'Der Benutzer meldet sich an.', scenarios: [], dependsOn: [] },
    { id: 'r2', capability: 'core', title: 'Logout', text: 'Der Benutzer meldet sich ab.', scenarios: [], dependsOn: ['Login'] },
  ],
  tasks: [],
};
const plan = {
  specVersionId: VID,
  items: [
    { requirementKey: 'k1', title: 'Login', scenarioTitles: [], blockedBy: [], action: 'CREATE', ticketKey: null },
    { requirementKey: 'k2', title: 'Logout', scenarioTitles: [], blockedBy: ['Login'], action: 'CREATE', ticketKey: null },
  ],
};
const questions = [
  { id: 'q1', specVersionId: VID, text: 'Rundung?', askedBy: 'tom', status: 'OPEN', answer: null, answeredBy: null },
];

async function fixtures(page: Page, role: string) {
  await page.route('**/api/**', async route => {
    const path = new URL(route.request().url()).pathname;
    if (!path.startsWith('/api/')) { await route.continue(); return; }
    let body: unknown = {};
    if (path === '/api/auth/me') body = { personaId: 'tester', username: 'tester', admin: false, auditor: false };
    else if (path === '/api/personas') body = [{ id: 'tester', name: 'Tester', role, avatarColor: '#333333' }];
    else if (path === '/api/projects') body = [];
    else if (path === '/api/my-day') body = { tasks: [] };
    else if (path.startsWith('/api/sub-issues/')) body = { parent: null, children: [], total: 0, done: 0 };
    else if (path === '/api/integrations/jira/status') body = { enabled: false };
    else if (path === '/api/work-items/PROJ-347') body = item;
    else if (path === '/api/work-items/PROJ-347/spec') body = approvedSpec;
    else if (path === `/api/specs/${VID}/ticket-plan`) body = plan;
    else if (path === `/api/specs/${VID}/questions`) body = questions;
    else if (path === '/api/ai/models') body = [{ provider: 'anthropic', model: 'claude-sonnet-5', label: 'Claude Sonnet 5', capabilities: [], isDefault: true }];
    else if (path.startsWith('/api/ai/models/selection/')) body = null;
    await route.fulfill({ json: body });
  });
}

test('developer previews tickets, must confirm, and sees the blocking dependency', async ({ page }) => {
  await fixtures(page, 'DEV');
  await page.goto('/items/PROJ-347/spec');
  await expect(page.getByText('Blockiert durch: Login')).toBeVisible();
  const create = page.getByRole('button', { name: 'Tickets anlegen' });
  await expect(create).toBeDisabled();
  await page.getByLabel('Ich habe die Vorschau geprüft').check();
  await expect(create).toBeEnabled();
  const violations = (await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21aa']).analyze()).violations;
  expect(violations.filter(v => v.impact === 'critical' || v.impact === 'serious')).toEqual([]);
});

test('developer sees the ask form for questions', async ({ page }) => {
  await fixtures(page, 'DEV');
  await page.goto('/items/PROJ-347/spec');
  await expect(page.getByRole('textbox', { name: 'Neue Rückfrage' })).toBeVisible();
  const violations = (await new AxeBuilder({ page }).include('section[aria-labelledby="spec-questions-heading"]').withTags(['wcag2a', 'wcag2aa', 'wcag21aa']).analyze()).violations;
  expect(violations.filter(v => v.impact === 'critical' || v.impact === 'serious')).toEqual([]);
});

test('author sets a dependency on a draft requirement', async ({ page }) => {
  await fixtures(page, 'DEV');
  const draftSpec = { ...approvedSpec, status: 'DRAFT', versions: [{ id: VID, versionNo: 2, status: 'DRAFT' }],
    requirements: approvedSpec.requirements.map((r, i) => ({ ...r, requirementKey: `k${i + 1}`, dependsOn: [] })) };
  let saved: unknown;
  await page.route('**/api/work-items/PROJ-347/spec', route => route.fulfill({ json: draftSpec }));
  await page.route(`**/api/specs/${VID}/requirements/*/dependencies`, async route => {
    saved = route.request().postDataJSON();
    await route.fulfill({ json: draftSpec });
  });
  await page.goto('/items/PROJ-347/spec');
  await page.getByRole('button', { name: 'Abhängigkeiten' }).nth(1).click();
  await page.getByRole('checkbox', { name: 'Login' }).check();
  await page.getByRole('button', { name: 'Abhängigkeiten speichern' }).click();
  await expect.poll(() => saved).toEqual({ dependsOn: ['k1'] });
});

test('QA sees open questions without an ask form', async ({ page }) => {
  await fixtures(page, 'QA');
  await page.goto('/items/PROJ-347/spec');
  await expect(page.getByText('Rundung?')).toBeVisible();
  await expect(page.getByRole('textbox', { name: 'Neue Rückfrage' })).toHaveCount(0);
});
