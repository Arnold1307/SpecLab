import { test, expect, type Page } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';

async function a11y(page: Page, where: string) {
  const result = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21aa', 'wcag22aa']).analyze();
  const serious = result.violations.filter((v) => v.impact === 'serious' || v.impact === 'critical');
  expect(serious, `${where}: ${serious.map((v) => v.id).join(', ')}`).toEqual([]);
}

async function asPersona(page: Page, label: string) {
  await page.getByLabel('Person wechseln').click();
  await page.getByRole('option', { name: label }).click();
}

async function answerFirst(page: Page, nextQuestion: RegExp) {
  await page.getByRole('group', { name: 'Antwortvorschläge' }).getByRole('button').first().click();
  await expect(page.getByRole('list', { name: 'Gesprächsverlauf' })).toContainText(nextQuestion);
}

test('Stufe 1: vom JIRA-Ticket zur freigegebenen Spec – ohne Kommando', async ({ page, request }) => {
  await request.post('/api/demo/reset', { headers: { 'X-Persona': 'lena' } });

  await page.goto('/');
  await asPersona(page, 'Lena · RE');
  await expect(page.getByRole('heading', { level: 1 })).toContainText('Lena');
  await a11y(page, 'Mein Tag');

  // Ticket übernehmen
  await page.getByRole('link', { name: 'Neu anlegen' }).click();
  await page.getByRole('button', { name: /PROJ-347/ }).click();
  await expect(page.getByText('openwiki/payment.md@a3f9c2')).toBeVisible();
  await a11y(page, 'Neues Feature');
  await page.getByRole('button', { name: 'Feature anlegen & Werkstatt starten' }).click();
  await expect(page).toHaveURL(/\/items\/PROJ-347\/werkstatt$/);

  // ① Verstehen
  await expect(page.getByRole('list', { name: 'Gesprächsverlauf' })).toContainText('Zahlungsanbieter');
  await a11y(page, 'Werkstatt');
  await answerFirst(page, /Soft Declines/);
  await answerFirst(page, /Circuit Breaker/);
  await answerFirst(page, /Wie viele Versuche/);
  await answerFirst(page, /Herz und Nieren/);
  await expect(page.getByRole('region', { name: 'Deine Spec entsteht' })).toContainText('Position des Retry-Layers');

  // ② Prüfen
  await page.getByRole('button', { name: 'Weiter zu Schritt ②' }).click();
  await expect(page.getByRole('list', { name: 'Gesprächsverlauf' })).toContainText('Randfall');
  await answerFirst(page, /Fehlerpfad/);
  await answerFirst(page, /Nebenläufigkeit/);
  await answerFirst(page, /Datenschutz/);
  await answerFirst(page, /Performance/);
  await answerFirst(page, /Widerspruch zum Code/);
  await answerFirst(page, /Alle sechs Bereiche/);
  await expect(page.getByText('Geprüft: 6 von 6 Bereichen')).toBeVisible();

  // ③ Spec erzeugen
  await page.getByRole('button', { name: 'Weiter zu Schritt ③: Spec erzeugen' }).click();
  await expect(page).toHaveURL(/\/items\/PROJ-347\/spec$/);
  await expect(page.getByRole('region', { name: 'Qualitätsampel' })).toContainText('Grün');
  await expect(page.getByText('Angenommen').first()).toBeVisible();
  await a11y(page, 'Spec');
  await page.getByRole('button', { name: 'Als Dateien im Repo ansehen' }).click();
  await expect(page.getByText(/specs\/payment\/spec\.md/)).toBeVisible();
  await page.getByRole('button', { name: 'Als Dokument ansehen' }).click();

  // ④ Einreichen (grüne Ampel → ohne Rückfrage)
  await page.getByRole('button', { name: 'Zur Freigabe einreichen' }).click();
  await expect(page).toHaveURL(/\/items\/PROJ-347\/freigabe$/);
  await a11y(page, 'Freigabe');

  // Gate 1: Tom und Lena geben frei
  await asPersona(page, 'Tom · Dev');
  await page.getByRole('button', { name: 'Freigeben' }).click();
  await expect(page.getByRole('region', { name: 'Freigabe' })).toContainText('Dev: Tom hat freigegeben');
  await asPersona(page, 'Lena · RE');
  await page.getByRole('button', { name: 'Freigeben' }).click();
  await expect(page.getByRole('status').filter({ hasText: 'Freigegeben.' })).toBeVisible();

  // Board: PROJ-347 in Umsetzung, JIRA In Progress
  await page.getByRole('link', { name: 'Board' }).click();
  const umsetzung = page.getByRole('region', { name: /Umsetzung \(JIRA: In Progress\)/ });
  await expect(umsetzung.getByRole('link', { name: /PROJ-347/ })).toBeVisible();
  await a11y(page, 'Board');
});
