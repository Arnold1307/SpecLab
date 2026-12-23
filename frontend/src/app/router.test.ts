import { describe, expect, it } from 'vitest';
import routerSource from './router.tsx?raw';
import indexHtml from '../../index.html?raw';

// Checked against the source, not the router object: React Router replaces `lazy` with the loaded
// component once a route is visited, so the object state depends on test order.
describe('router', () => {
  it('imports pages only through dynamic import, so each route is its own chunk', () => {
    expect(routerSource).not.toMatch(/^import .* from '@\/pages\//m);
    expect(routerSource).not.toMatch(/^import .* from '@\/features\/settings\//m);
    expect(routerSource.match(/import\('@\/pages\//g)?.length).toBeGreaterThan(20);
  });

  it('keeps the work item tabs as lazy children of the item layout', () => {
    for (const tab of ['OverviewTab', 'WorkshopTab', 'SpecTab', 'ReviewTab', 'AcceptanceTab', 'ReleaseTab', 'RetroTab', 'ComplianceTraceTab']) {
      expect(routerSource).toContain(`import('@/pages/workitem/${tab}')`);
    }
  });

  it('shows a recovery page when a route chunk fails to load', () => {
    expect(routerSource).toContain('errorElement: <RouteErrorPage />');
  });
});

describe('index.html', () => {
  it('loads no font or script from third-party hosts', () => {
    expect(indexHtml).not.toMatch(/fonts\.(googleapis|gstatic)\.com/);
    expect(indexHtml).not.toMatch(/<link[^>]+href="https?:\/\//);
  });
});
