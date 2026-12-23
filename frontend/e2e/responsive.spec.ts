import { expect, test, type Page } from '@playwright/test';

// Responsive layout checks (WS-19 T5). API responses are mocked, as in the other specs.
async function fixtures(page: Page) {
  await page.route('**/api/**', async route => {
    const path = new URL(route.request().url()).pathname;
    let body: unknown = {};
    if (path === '/api/auth/me') body = { personaId: 'auditor', username: 'auditor', admin: false, auditor: true };
    else if (path === '/api/personas') body = [{ id: 'auditor', name: 'Revision', role: 'QA', avatarColor: '#333333' }];
    else if (path === '/api/projects') body = [];
    else if (path === '/api/my-day') body = { persona: { id: 'auditor', name: 'Revision' }, tasks: [], stats: { inWork: 0, awaitingApproval: 0, inAcceptance: 0, liveThisWeek: 0 } };
    else if (path.startsWith('/api/sub-issues/')) body = { parent: null, children: [], total: 0, done: 0 };
    else if (path === '/api/integrations/jira/status') body = { enabled: false };
    else if (path === '/api/audit/verify') body = { valid: true, totalEntries: 0, firstCorruptedSeq: null, headHash: null, message: 'Kette intakt.' };
    else if (path === '/api/audit') body = { content: [], totalPages: 0, totalElements: 0 };
    await route.fulfill({ json: body });
  });
}

for (const width of [390, 768, 1280]) {
  test(`Mein Tag remains usable at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 800 });
    await fixtures(page);
    await page.goto('/');
    await expect(page.getByRole('link', { name: 'Feature anlegen' })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Board öffnen' })).toBeVisible();
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(width);
  });
}

test.describe('phone width (390 px)', () => {
  test.use({ viewport: { width: 390, height: 844 } });

  test('page does not scroll horizontally and the content keeps usable width', async ({ page }) => {
    await fixtures(page);
    await page.goto('/audit');
    await expect(page.getByRole('heading', { name: 'Audit-Log', exact: true })).toBeVisible();

    const metrics = await page.evaluate(() => ({
      scrollWidth: document.documentElement.scrollWidth,
      innerWidth: window.innerWidth,
      mainWidth: document.getElementById('main')?.getBoundingClientRect().width ?? 0,
    }));
    expect(metrics.scrollWidth).toBeLessThanOrEqual(metrics.innerWidth);
    expect(metrics.mainWidth).toBeGreaterThanOrEqual(340);
  });

  test('navigation is a drawer opened from the header and closes after choosing a page', async ({ page }) => {
    await fixtures(page);
    await page.goto('/audit');
    await expect(page.getByRole('heading', { name: 'Audit-Log', exact: true })).toBeVisible();

    await expect(page.getByRole('navigation', { name: 'Hauptnavigation' })).toBeHidden();
    await page.getByRole('button', { name: 'Navigation öffnen' }).click();
    const drawer = page.getByRole('dialog', { name: 'Hauptnavigation' });
    await expect(drawer).toBeVisible();
    await drawer.getByRole('link', { name: 'Board' }).click();
    await expect(page).toHaveURL(/\/board$/);
    await expect(drawer).toBeHidden();
  });
});

test.describe('desktop width (1280 px)', () => {
  test.use({ viewport: { width: 1280, height: 800 } });

  test('sidebar stays visible and the drawer trigger is hidden', async ({ page }) => {
    await fixtures(page);
    await page.goto('/audit');
    await expect(page.getByRole('navigation', { name: 'Hauptnavigation' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'Navigation öffnen' })).toBeHidden();
  });
});

test.describe('reflow at 320 px (WCAG 1.4.10)', () => {
  test.use({ viewport: { width: 320, height: 640 } });

  test('no horizontal page scroll at 320 CSS px', async ({ page }) => {
    await fixtures(page);
    await page.goto('/audit');
    await expect(page.getByRole('heading', { name: 'Audit-Log', exact: true })).toBeVisible();
    const scrollWidth = await page.evaluate(() => document.documentElement.scrollWidth);
    expect(scrollWidth).toBeLessThanOrEqual(320);
  });
});

test.describe('drawer keyboard path (phone width)', () => {
  test.use({ viewport: { width: 390, height: 844 } });

  test('Escape closes the drawer and focus returns to the trigger', async ({ page }) => {
    await fixtures(page);
    await page.goto('/audit');
    await expect(page.getByRole('heading', { name: 'Audit-Log', exact: true })).toBeVisible();
    const trigger = page.getByRole('button', { name: 'Navigation öffnen' });
    await trigger.click();
    await expect(page.getByRole('dialog', { name: 'Hauptnavigation' })).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(page.getByRole('dialog', { name: 'Hauptnavigation' })).toBeHidden();
    await expect(trigger).toBeFocused();
  });
});
