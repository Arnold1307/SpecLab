import { ErrorNote } from '@/shared/ErrorNote';
import { useEffect, useState, type FormEvent } from 'react';
import { apiFetch } from '@/api/client';
import { usePersona } from '@/app/personaContext';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';

/** Hand-typed: GET/PUT /api/admin/settings are not in schema.d.ts yet. Mirrors SettingsService.SettingView. */
export interface SettingView {
  key: string;
  present: boolean;
  secret: boolean;
  maskedValue: string | null;
}

const LABELS: Record<string, string> = {
  'ai.base-url': 'KI: Basis-URL',
  'ai.api-key': 'KI: API-Key',
  'ai.model': 'KI: Modell',
  'jira.base-url': 'Jira: Basis-URL',
  'jira.email': 'Jira: E-Mail',
  'jira.api-token': 'Jira: API-Token',
  'jira.project-key': 'Jira: Projektschlüssel',
};

const JIRA_NOTE = 'Änderungen wirken sofort. Aktiviert wird Jira nur über SPECLAB_JIRA_ENABLED beim Start.';

/** Nur Admins laden die Einstellungen. Andere sehen einen Hinweis, ohne dass eine Anfrage fehlschlägt. */
export default function AdminSettingsPage() {
  const { admin } = usePersona();
  if (!admin) {
    return (
      <section className="space-y-2">
        <h1 className="text-2xl font-semibold tracking-tight">Einstellungen</h1>
        <p className="text-sm text-muted-foreground">
          Nur Administratoren können die Verbindungswerte (KI, Jira) sehen und ändern.
        </p>
      </section>
    );
  }
  return <AdminSettingsEditor />;
}

function AdminSettingsEditor() {
  const [items, setItems] = useState<SettingView[] | null>(null);
  const [loadError, setLoadError] = useState<Error | null>(null);

  async function fetchSettings(): Promise<SettingView[]> {
    const response = await apiFetch('/api/admin/settings');
    if (!response.ok) throw new Error(String(response.status));
    return (await response.json()) as SettingView[];
  }

  async function load() {
    setItems(await fetchSettings());
  }

  // Initial load in promise callbacks: the effect body itself sets no state.
  const toLoadError = (e: unknown) =>
    e instanceof Error && e.message === '403'
      ? new Error('Nur Administratoren können die Einstellungen sehen. Melde dich mit einem Admin-Konto an.')
      : new Error('Einstellungen konnten nicht geladen werden.');
  function retryLoad() {
    setLoadError(null);
    fetchSettings().then(setItems).catch((e) => setLoadError(toLoadError(e)));
  }
  useEffect(() => {
    let active = true;
    fetchSettings()
      .then((list) => { if (active) setItems(list); })
      .catch((e) => { if (active) setLoadError(toLoadError(e)); });
    return () => { active = false; };
  }, []);

  if (loadError) return <ErrorNote error={loadError} onRetry={retryLoad} />;
  if (!items) return <p>Lade Einstellungen …</p>;

  return (
    <section className="space-y-6">
      <h1 className="text-xl font-semibold">Einstellungen</h1>
      <SettingGroup title="KI" items={items.filter((i) => i.key.startsWith('ai.'))} onSaved={load} />
      <SettingGroup title="Jira" note={JIRA_NOTE} items={items.filter((i) => i.key.startsWith('jira.'))} onSaved={load} />
    </section>
  );
}

function SettingGroup({ title, note, items, onSaved }: {
  title: string; note?: string; items: SettingView[]; onSaved: () => Promise<void>;
}) {
  return (
    <div className="space-y-3">
      <h2 className="font-medium">{title}</h2>
      {note && <p className="text-sm text-muted-foreground">{note}</p>}
      {items.map((item) => (
        <SettingRow key={item.key} item={item} onSaved={onSaved} />
      ))}
    </div>
  );
}

function SettingRow({ item, onSaved }: { item: SettingView; onSaved: () => Promise<void> }) {
  const [editing, setEditing] = useState(false);
  const [value, setValue] = useState('');
  const [error, setError] = useState<string | null>(null);
  const label = LABELS[item.key] ?? item.key;
  const inputId = `setting-${item.key}`;
  const shown = item.secret ? (item.present ? 'gesetzt' : 'nicht gesetzt') : (item.maskedValue ?? '');

  async function save(e: FormEvent) {
    e.preventDefault();
    setError(null);
    const response = await apiFetch(`/api/admin/settings/${item.key}`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ value }),
    });
    if (!response.ok) {
      const problem = (await response.json().catch(() => ({}))) as { detail?: string };
      setError(problem.detail ?? 'Speichern fehlgeschlagen.');
      return;
    }
    setEditing(false);
    setValue('');
    await onSaved();
  }

  return (
    <form onSubmit={save} className="space-y-2 rounded-lg border border-border p-3">
      <Label htmlFor={inputId}>{label}</Label>
      {editing ? (
        <div className="flex items-center gap-2">
          <Input
            id={inputId}
            type={item.secret ? 'password' : 'text'}
            value={value}
            onChange={(e) => setValue(e.target.value)}
            autoComplete="off"
          />
          <Button type="submit" size="sm">Speichern</Button>
          <Button type="button" variant="ghost" size="sm" onClick={() => { setEditing(false); setError(null); }}>
            Abbrechen
          </Button>
        </div>
      ) : (
        <div className="flex items-center gap-2">
          <span id={inputId} className="text-sm">{shown || '—'}</span>
          <Button type="button" variant="ghost" size="sm" onClick={() => setEditing(true)}>Ändern</Button>
        </div>
      )}
      {error && <p role="alert" className="text-sm text-destructive">{error}</p>}
    </form>
  );
}
