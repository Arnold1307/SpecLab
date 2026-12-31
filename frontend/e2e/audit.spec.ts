import { expect, test, type Page } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';

// Isolated browser smoke tests. API authorization, persistence and tamper detection are covered
// against PostgreSQL by AuditControllerIntegrationTest; these fixtures exercise the rendered UI.
const timestamp = '2026-10-18T10:00:00Z';
const item = { id: 'item', key: 'PROJ-347', title: 'SSO einführen', stage: 'DRAFT', ticketStatus: 'OPEN' };

async function fixtures(page: Page) {
  await page.route('**/api/**', async route => {
    const path = new URL(route.request().url()).pathname;
    if (!path.startsWith('/api/')) { await route.continue(); return; }
    let body: unknown = {};
    if (path === '/api/auth/me') body = { personaId: 'auditor', username: 'auditor', admin: false, auditor: true };
    else if (path === '/api/personas') body = [{ id: 'auditor', name: 'Revision', role: 'QA', avatarColor: '#333333' }];
    else if (path === '/api/projects') body = [];
    else if (path === '/api/my-day') body = { tasks: [] };
    else if (path.startsWith('/api/sub-issues/')) body = { parent: null, children: [], total: 0, done: 0 };
    else if (path === '/api/integrations/jira/status') body = { enabled: false };
    else if (path === '/api/work-items/PROJ-347') body = item;
    else if (path === '/api/audit/verify') body = { valid: false, totalEntries: 1, firstCorruptedSeq: 7, headHash: null, message: 'Hash stimmt nicht überein.' };
    else if (path === '/api/audit/export/csv') {
      await route.fulfill({ contentType: 'text/csv', headers: { 'Content-Disposition': 'attachment; filename="audit-log.csv"' }, body: 'seq,action\r\n7,GATE_APPROVED\r\n' }); return;
    } else if (path === '/api/audit') body = { content: [{ seq: 7, occurredAt: timestamp, actorAccountId: 'account-id', actorKind: 'USER', action: 'GATE_APPROVED', targetType: 'WORK_ITEM', targetId: 'item', details: '{}', hash: 'a'.repeat(64) }], totalPages: 1, totalElements: 1 };
    else if (path === '/api/compliance/trace/PROJ-347') body = {
      workItem: item, specVersions: [], specProvenance: [], workshopDecisions: [], workshopTranscript: [], approvals: [],
      auditEvents: [], transitions: [], release: null,
      gaps: [{ code: 'GAP_NO_SPEC', severity: 'CRITICAL', message: 'Spezifikation fehlt.' }],
      auditHeadHash: 'a'.repeat(64), generatedAt: timestamp,
    };
    await route.fulfill({ json: body });
  });
}

test('auditor verifies a corrupt chain and downloads CSV', async ({ page }) => {
  await fixtures(page);
  await page.goto('/audit');
  await expect(page.getByRole('heading', { name: 'Audit-Log', exact: true })).toBeVisible();
  await expect(page.getByText('GATE_APPROVED', { exact: true })).toBeVisible();
  await page.getByRole('button', { name: 'Kette prüfen' }).click();
  await expect(page.getByText('Manipulation bei Sequenz #7')).toBeVisible();
  const downloaded = page.waitForEvent('download');
  await page.getByRole('button', { name: 'CSV exportieren' }).click();
  expect((await downloaded).suggestedFilename()).toBe('audit-log.csv');
  const violations = (await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21aa']).analyze()).violations;
  expect(violations.filter(v => v.impact === 'critical' || v.impact === 'serious')).toEqual([]);
});

test('trace makes missing lifecycle evidence and watermark visible', async ({ page }) => {
  await fixtures(page);
  await page.goto('/items/PROJ-347/compliance');
  await expect(page.getByRole('heading', { name: 'Compliance & Trace' })).toBeVisible();
  await expect(page.getByText('Spezifikation fehlt.')).toBeVisible();
  await expect(page.getByText('Kein Release-Nachweis vorhanden.')).toBeVisible();
  await expect(page.getByText('a'.repeat(64), { exact: true })).toBeVisible();
});
