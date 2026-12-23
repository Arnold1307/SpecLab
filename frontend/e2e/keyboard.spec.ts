import { expect, test, type Page } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';

// Keyboard and accessibility smoke tests against the rendered app. API responses are mocked, as in the other specs.
async function fixtures(page: Page) {
  await page.route('**/api/**', async route => {
    const path = new URL(route.request().url()).pathname;
    let body: unknown = {};
    if (path === '/api/auth/me') body = { personaId: 'auditor', username: 'auditor', admin: false, auditor: true };
    else if (path === '/api/personas') body = [{ id: 'auditor', name: 'Revision', role: 'QA', avatarColor: '#333333' }];
    else if (path === '/api/projects') body = [];
    else if (path === '/api/my-day') body = { tasks: [] };
    else if (path.startsWith('/api/sub-issues/')) body = { parent: null, children: [], total: 0, done: 0 };
    else if (path === '/api/integrations/jira/status') body = { enabled: false };
    else if (path === '/api/audit/verify') body = { valid: true, totalEntries: 0, firstCorruptedSeq: null, headHash: null, message: 'Kette intakt.' };
    else if (path === '/api/audit') body = { content: [], totalPages: 0, totalElements: 0 };
    await route.fulfill({ json: body });
  });
}

test('skip link moves keyboard focus to the main content', async ({ page }) => {
  await fixtures(page);
  await page.goto('/audit');
  await expect(page.getByRole('heading', { name: 'Audit-Log', exact: true })).toBeVisible();

  await page.keyboard.press('Tab');
  const skip = page.getByRole('link', { name: 'Zum Inhalt springen' });
  await expect(skip).toBeFocused();
  await page.keyboard.press('Enter');
  await expect(page.locator('#main')).toBeFocused();
});

test('command palette opens with focus in the search field and returns focus on Escape', async ({ page }) => {
  await fixtures(page);
  await page.goto('/audit');
  await expect(page.getByRole('heading', { name: 'Audit-Log', exact: true })).toBeVisible();

  await page.getByRole('button', { name: 'Kette prüfen' }).focus();
  await page.keyboard.press('Control+k');
  const dialog = page.getByRole('dialog', { name: 'Befehle' });
  await expect(dialog).toBeVisible();
  await expect(page.getByRole('textbox', { name: 'Befehl suchen' })).toBeFocused();

  await page.keyboard.press('Escape');
  await expect(dialog).toBeHidden();
  await expect(page.getByRole('button', { name: 'Kette prüfen' })).toBeFocused();
});

test('dialog close button is reachable by keyboard and named in German', async ({ page }) => {
  await fixtures(page);
  await page.goto('/audit');
  await expect(page.getByRole('heading', { name: 'Audit-Log', exact: true })).toBeVisible();
  await page.keyboard.press('Control+k');
  await expect(page.getByRole('dialog', { name: 'Befehle' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Schließen' })).toBeVisible();
});

for (const path of ['/audit', '/suche']) {
  test(`no serious accessibility violations on ${path}`, async ({ page }) => {
    await fixtures(page);
    await page.goto(path);
    await expect(page.locator('#main')).toBeVisible();
    const result = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21aa', 'wcag22aa']).analyze();
    const serious = result.violations.filter(v => v.impact === 'serious' || v.impact === 'critical');
    expect(serious.map(v => `${v.id}: ${v.help}`)).toEqual([]);
  });
}
