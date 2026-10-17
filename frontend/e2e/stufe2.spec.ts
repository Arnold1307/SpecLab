import { test, expect, type Page } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';

async function a11y(page: Page, where: string) {
  const result = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21aa', 'wcag22aa'])
    .analyze();
  const serious = result.violations.filter((v) => v.impact === 'serious' || v.impact === 'critical');
  expect(serious, `${where}: ${serious.map((v) => v.id).join(', ')}`).toEqual([]);
}

async function loginAs(page: Page, username: string, password = 'speclab-demo') {
  await page.goto('/');
  const logoutBtn = page.getByRole('button', { name: /Abmelden/i });
  if (await logoutBtn.isVisible().catch(() => false)) {
    await logoutBtn.click();
  }
  await expect(page.locator('#login-username')).toBeVisible();
  await page.locator('#login-username').fill(username);
  await page.locator('#login-password').fill(password);
  await page.getByRole('button', { name: 'Anmelden' }).click();
  await expect(page.locator('#login-username')).toBeHidden();
}

async function resetDemo(page: Page) {
  await loginAs(page, 'lena', 'speclab-demo');
  const ok = await page.evaluate(async () => {
    await fetch('/api/auth/status');
    const xsrfCookie = document.cookie
      .split('; ')
      .find((row) => row.startsWith('XSRF-TOKEN='))
      ?.split('=')[1];
    const res = await fetch('/api/demo/reset', {
      method: 'POST',
      headers: xsrfCookie ? { 'X-XSRF-TOKEN': decodeURIComponent(xsrfCookie) } : {},
    });
    return res.status === 204;
  });
  expect(ok).toBe(true);
}

test('Workflow Board & Approval Modal – Filterung und Entscheidung', async ({ page }) => {
  await resetDemo(page);

  await loginAs(page, 'paul');
  await page.goto('/workflows/board');
  await a11y(page, 'Workflow Board');

  // Filter "Meine Freigaben"
  await page.getByRole('button', { name: /Meine Freigaben/i }).click();
  await expect(page.getByTestId('board-card-PROJ-365')).toBeVisible();

  // Entscheidung im Modal erfassen
  await page.getByTestId('board-card-PROJ-365').getByRole('button', { name: /Entscheiden/i }).click();
  await expect(page.getByTestId('approval-modal')).toBeVisible();
  await page.locator('#approval-comment').fill('Fachlich durch PO freigegeben.');
  await page.getByRole('button', { name: 'Entscheidung übermitteln' }).click();
  await expect(page.getByTestId('approval-modal')).toBeHidden();

  await a11y(page, 'Workflow Board after Approval');
});

test('Workflow Rejection – Spec returns to DRAFT with feedback', async ({ page }) => {
  await resetDemo(page);

  // Paul ist Product Owner und offener Reviewer für PROJ-365 im proposal stage
  await loginAs(page, 'paul');
  await page.goto('/items/PROJ-365/freigabe');

  await page.getByRole('button', { name: 'Freigabe entscheiden' }).click();
  await expect(page.getByTestId('approval-modal')).toBeVisible();
  await page.getByRole('button', { name: 'Nachbessern' }).click();
  await page.locator('#approval-comment').fill('Retry-Grenze fehlt für Zahlungsanbieter');
  await page.getByRole('button', { name: 'Entscheidung übermitteln' }).click();
  await expect(page.getByTestId('approval-modal')).toBeHidden();

  // Workflow zeigt pausierten Zustand an
  await expect(page.getByRole('status', { name: /Pausiert \(Nachbesserung\)/i })).toBeVisible();
  await a11y(page, 'After Rejection');
});

test('Candidate Pages Honest State & Accessibility', async ({ page }) => {
  await resetDemo(page);

  await loginAs(page, 'lena');

  // Gate 2 Abnahmen
  await page.goto('/abnahmen');
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Abnahmen (Gate 2)');
  await a11y(page, 'Abnahmen Gate 2');

  // Ask Code
  await page.goto('/ask-code');
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Frag den Code');
  await a11y(page, 'Frag den Code');

  // Versions & Releases
  await page.goto('/versions');
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Versionen, Releases & Archiv');
  await a11y(page, 'Versionen');
});
