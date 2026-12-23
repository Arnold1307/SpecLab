import { expect, test, type Page } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';

// API-mocked browser test for the admin webhook page. The persistence, signing and delivery rules are covered
// by the backend tests (WebhookAdminApiTest, WebhookRelayIntegrationTest); this exercises the rendered flow.
const SECRET = 'whsec_e2e-test-secret-value';
const hook = {
  id: 'hook-1', name: 'Freigabe-Bot', url: 'https://hooks.example.org/speclab', eventTypes: ['spec.approved'],
  enabled: true, createdBy: 'admin', createdAt: '2026-12-20T10:00:00Z',
};
const delivery = {
  id: 'd-1', eventType: 'spec.approved', status: 'DELIVERED', attempts: 1, lastStatus: 204, lastError: null,
  createdAt: '2026-12-20T10:01:00Z', updatedAt: '2026-12-20T10:01:02Z',
};

type Calls = { created: unknown[]; toggled: unknown[]; deleted: string[] };

async function fixtures(page: Page): Promise<Calls> {
  const calls: Calls = { created: [], toggled: [], deleted: [] };
  let hooks = [hook];
  await page.route('**/api/**', async route => {
    const request = route.request();
    const path = new URL(request.url()).pathname;
    const method = request.method();
    if (path === '/api/auth/me') return route.fulfill({ json: { personaId: 'admin', username: 'admin', admin: true, auditor: false } });
    if (path === '/api/personas') return route.fulfill({ json: [{ id: 'admin', name: 'Admin', role: 'PO', avatarColor: '#333333' }] });
    if (path === '/api/projects') return route.fulfill({ json: [] });
    if (path === '/api/my-day') return route.fulfill({ json: { tasks: [] } });
    if (path === '/api/integrations/jira/status') return route.fulfill({ json: { enabled: false } });
    if (path === '/api/admin/webhooks' && method === 'GET') return route.fulfill({ json: hooks });
    if (path === '/api/admin/webhooks' && method === 'POST') {
      const body = request.postDataJSON();
      calls.created.push(body);
      const created = { ...hook, id: 'hook-2', name: body.name, url: body.url, eventTypes: body.eventTypes };
      hooks = [...hooks, created];
      return route.fulfill({ status: 201, json: { subscription: created, secret: SECRET } });
    }
    if (path === '/api/admin/webhooks/hook-1/deliveries') return route.fulfill({ json: [delivery] });
    if (path === '/api/admin/webhooks/hook-1' && method === 'PATCH') {
      calls.toggled.push(request.postDataJSON());
      hooks = hooks.map(h => (h.id === 'hook-1' ? { ...h, enabled: false } : h));
      return route.fulfill({ json: { ...hook, enabled: false } });
    }
    if (path === '/api/admin/webhooks/hook-1' && method === 'DELETE') {
      calls.deleted.push('hook-1');
      hooks = hooks.filter(h => h.id !== 'hook-1');
      return route.fulfill({ status: 204, body: '' });
    }
    return route.fulfill({ json: {} });
  });
  return calls;
}

test('admin lists, inspects, disables and deletes webhooks', async ({ page }) => {
  const calls = await fixtures(page);
  await page.goto('/admin/webhooks');
  await expect(page.getByRole('heading', { name: 'Webhooks', exact: true })).toBeVisible();
  await expect(page.getByText('Freigabe-Bot')).toBeVisible();

  await page.getByRole('button', { name: 'Zustellungen: Freigabe-Bot' }).click();
  await expect(page.getByRole('cell', { name: 'DELIVERED' })).toBeVisible();

  await page.getByRole('button', { name: 'Deaktivieren: Freigabe-Bot' }).click();
  await expect.poll(() => calls.toggled).toEqual([{ enabled: false }]);

  await page.getByRole('button', { name: 'Löschen: Freigabe-Bot' }).click();
  await page.getByRole('button', { name: 'Löschen bestätigen: Freigabe-Bot' }).click();
  await expect.poll(() => calls.deleted).toEqual(['hook-1']);
  await expect(page.getByText('Noch keine Webhooks angelegt.')).toBeVisible();
});

test('new webhook shows its secret once and sends the chosen events', async ({ page }) => {
  const calls = await fixtures(page);
  await page.goto('/admin/webhooks');
  await page.getByLabel('Name').fill('CI-Trigger');
  await page.getByLabel('Ziel-URL (https)').fill('https://ci.example.org/hook');
  await page.getByRole('checkbox', { name: /Spezifikation freigegeben/ }).check();
  await page.getByRole('checkbox', { name: /Release erstellt/ }).check();
  await page.getByRole('button', { name: 'Webhook anlegen' }).click();

  await expect(page.getByRole('status').getByText(SECRET)).toBeVisible();
  expect(calls.created).toEqual([{
    name: 'CI-Trigger', url: 'https://ci.example.org/hook', eventTypes: ['spec.approved', 'spec.released'],
  }]);
  // Nach dem Schließen ist das Geheimnis nicht mehr sichtbar.
  await page.getByRole('button', { name: 'Verstanden' }).click();
  await expect(page.getByText(SECRET)).toHaveCount(0);

  const violations = (await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21aa']).analyze()).violations;
  expect(violations.filter(v => v.impact === 'critical' || v.impact === 'serious')).toEqual([]);
});

test('create stays disabled until at least one event is chosen', async ({ page }) => {
  await fixtures(page);
  await page.goto('/admin/webhooks');
  await page.getByLabel('Name').fill('Ohne Ereignis');
  await page.getByLabel('Ziel-URL (https)').fill('https://ci.example.org/hook');
  await expect(page.getByRole('button', { name: 'Webhook anlegen' })).toBeDisabled();
});
