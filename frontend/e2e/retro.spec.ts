import { expect, test, type Page } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';

// Isolated browser check for the retro tab. API responses are mocked; the backend behaviour is covered by the retro API tests.
const VID = '00000000-0000-0000-0000-0000000000a1';
const item = { id: 'item', key: 'PROJ-347', title: 'SSO einführen', stage: 'DRAFT', ticketStatus: 'OPEN' };
const spec = {
  id: VID,
  workItemKey: 'PROJ-347',
  versionNo: 1,
  status: 'APPROVED',
  why: 'Weil',
  what: 'Was',
  designMd: '',
  outdated: false,
  changesRequested: false,
  openPoints: [],
  versions: [{ id: VID, versionNo: 1, status: 'APPROVED' }],
  requirements: [],
  tasks: [],
};
const retros = [
  {
    id: 'r1',
    createdAt: '2026-10-21T10:00:00Z',
    startedBy: 'tester',
    startedByName: 'Tester',
    model: 'claude',
    notes: [{ id: 'n1', text: 'Kunde meldet doppelte Abbuchung', source: 'Support 4711' }],
    findings: [
      {
        id: 'f1',
        text: 'Die Rundung war in der Spec nicht geklärt.',
        refs: [{ ref: 'q1', label: 'Rückfrage vom 20.10.2026 von Tom' }],
        proposal: { kind: 'DECISION', title: 'Rundung auf Cent', knowledgeId: 'k1', state: 'ALREADY_PROPOSED' },
      },
    ],
  },
];

async function fixtures(page: Page) {
  await page.route('**/api/**', async route => {
    const path = new URL(route.request().url()).pathname;
    if (!path.startsWith('/api/')) { await route.continue(); return; }
    let body: unknown = {};
    if (path === '/api/auth/me') body = { personaId: 'tester', username: 'tester', admin: false, auditor: false };
    else if (path === '/api/personas') body = [{ id: 'tester', name: 'Tester', role: 'PO', avatarColor: '#333333' }];
    else if (path === '/api/projects') body = [];
    else if (path === '/api/my-day') body = { tasks: [] };
    else if (path.startsWith('/api/sub-issues/')) body = { parent: null, children: [], total: 0, done: 0 };
    else if (path === '/api/integrations/jira/status') body = { enabled: false };
    else if (path === '/api/work-items/PROJ-347') body = item;
    else if (path === '/api/work-items/PROJ-347/spec') body = spec;
    else if (path === '/api/work-items/PROJ-347/retros') body = retros;
    else if (path === '/api/ai/models') body = [{ provider: 'anthropic', model: 'claude-sonnet-5', label: 'Claude Sonnet 5', capabilities: [], isDefault: true }];
    else if (path.startsWith('/api/ai/models/selection/')) body = null;
    await route.fulfill({ json: body });
  });
}

test('retro tab shows findings with references and proposal state, without axe violations', async ({ page }) => {
  await fixtures(page);
  await page.goto('/items/PROJ-347/retro');
  await expect(page.getByText('Die Rundung war in der Spec nicht geklärt.')).toBeVisible();
  await expect(page.getByText('Rückfrage vom 20.10.2026 von Tom')).toBeVisible();
  await expect(page.getByText('bereits vorgeschlagen')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Retro starten' })).toBeEnabled();
  const violations = (await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21aa']).analyze()).violations;
  expect(violations.filter(v => v.impact === 'critical' || v.impact === 'serious')).toEqual([]);
});
