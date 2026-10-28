import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { SpecComparePanel } from './SpecComparePanel';

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

const comparison = {
  fromVersion: 2,
  toVersion: 1,
  purposeChanged: true,
  scopeChanged: false,
  addedRequirements: ['Logout'],
  removedRequirements: ['Gastzugang'],
  changedRequirements: [{
    requirement: 'Login',
    fields: ['TEXT', 'SCENARIOS'],
    textChanges: [{ field: 'TEXT', before: 'Nutzer meldet sich an.', after: 'Nutzer meldet sich mit SSO an.' }],
  }],
  addedAssumptions: [],
  removedAssumptions: ['Der Nutzer hat ein Konto.'],
};

function mount(versions: { id?: string; versionNo?: number }[]) {
  return render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <SpecComparePanel specId="v2" versions={versions} />
  </QueryClientProvider>);
}

describe('SpecComparePanel', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('lists purpose, requirement and assumption changes against the other version', async () => {
    const fetchMock = vi.fn(async () => json(comparison));
    vi.stubGlobal('fetch', fetchMock);

    mount([{ id: 'v2', versionNo: 2 }, { id: 'v1', versionNo: 1 }]);

    expect(await screen.findByText('Neue Anforderung: Logout')).toBeInTheDocument();
    expect(screen.getByText('Entfernte Anforderung: Gastzugang')).toBeInTheDocument();
    expect(screen.getByText('Geändert: Login (Text, Szenarien)')).toBeInTheDocument();
    expect(screen.getByText('Warum wurde geändert.')).toBeInTheDocument();
    expect(screen.getByText('Entfernte Annahme: Der Nutzer hat ein Konto.')).toBeInTheDocument();
    expect(String((fetchMock.mock.calls[0] as unknown[])[0])).toContain('/api/specs/v2/compare/v1');
  });

  it('marks the added words of a text change and labels them for screen readers', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => json(comparison)));
    const { container } = mount([{ id: 'v2', versionNo: 2 }, { id: 'v1', versionNo: 1 }]);

    await screen.findByText('Neue Anforderung: Logout');
    const added = container.querySelectorAll('ins');
    expect(added).toHaveLength(1);
    expect(added[0]).toHaveTextContent('mit SSO');
    expect(added[0]).toHaveTextContent('ergänzt:');
    expect(container.querySelectorAll('del')).toHaveLength(0);
  });

  it('shows nothing when there is no other version to compare with', () => {
    vi.stubGlobal('fetch', vi.fn());
    const { container } = mount([{ id: 'v2', versionNo: 2 }]);
    expect(container).toBeEmptyDOMElement();
  });

  it('shows the server error with a retry action', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => json({ title: 'Nicht gefunden', detail: 'Diese Spec-Version gibt es nicht.' }, 404)));
    mount([{ id: 'v2', versionNo: 2 }, { id: 'v1', versionNo: 1 }]);
    expect(await screen.findByRole('alert')).toHaveTextContent('Diese Spec-Version gibt es nicht.');
    expect(screen.getByRole('button', { name: 'Erneut versuchen' })).toBeInTheDocument();
  });
});
