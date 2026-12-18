import { apiDetail } from '@/api/problem';
import { useEffect, useState, type FormEvent } from 'react';
import { Key, Plus, Trash2, Copy, Check, AlertTriangle } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert';
import { listTokens, createToken, revokeToken } from '@/api/tokenApi';
import { listProjects } from '@/api/projectApi';
import type { ApiTokenView, ProjectView } from '@/api/types';

// Must match ApiTokenService.ALLOWED_SCOPES in the backend — the API rejects anything else.
const AVAILABLE_SCOPES = [
  { id: 'workflow:read', label: 'Workflow-Status lesen' },
  { id: 'workflow:trigger', label: 'Workflow auslösen' },
  { id: 'spec:read', label: 'Spezifikationen lesen' },
  { id: 'spec:write', label: 'Spezifikationen bearbeiten' },
  { id: 'spec:export', label: 'Spezifikationen exportieren' },
  { id: 'project:read', label: 'Projekte lesen' },
  { id: 'idea:import', label: 'Lodestar-Ideen importieren' },
];

export default function TokensPage() {
  const [tokens, setTokens] = useState<ApiTokenView[]>([]);
  const [loading, setLoading] = useState(true);
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [projects, setProjects] = useState<ProjectView[]>([]);
  const [tokenProjectId, setTokenProjectId] = useState('');
  const [name, setName] = useState('');
  const [selectedScopes, setSelectedScopes] = useState<string[]>([
    'workflow:read',
    'spec:read',
  ]);
  const [expiresInDays, setExpiresInDays] = useState<number>(30);
  const [createdSecret, setCreatedSecret] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function load() {
    setLoading(true);
    setError(null);
    try {
      const data = await listTokens();
      setTokens(data);
    } catch (err) {
      setError(apiDetail(err) || 'Fehler beim Laden der API-Tokens');
    } finally {
      setLoading(false);
    }
  }

  // The first load runs in promise callbacks: the effect body itself sets no state.
  useEffect(() => {
    let active = true;
    listTokens()
      .then((data) => { if (active) setTokens(data); })
      .catch((err) => { if (active) setError(apiDetail(err) || 'Fehler beim Laden der API-Tokens'); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, []);

  async function handleCreate(e: FormEvent) {
    e.preventDefault();
    setError(null);
    if (selectedScopes.some((scope) => scope === 'spec:export' || scope === 'idea:import') && !tokenProjectId) {
      setError('Für spec:export und idea:import muss ein Projekt ausgewählt werden.');
      return;
    }
    try {
      const res = await createToken({
        name: name.trim(),
        projectId: tokenProjectId || undefined,
        scopes: selectedScopes,
        expiresInDays: expiresInDays > 0 ? expiresInDays : undefined,
      });
      setCreatedSecret(res.token);
      setName('');
      setTokenProjectId('');
      setShowCreateModal(false);
      await load();
    } catch (err) {
      setError(apiDetail(err) || 'Fehler beim Erstellen des Tokens');
    }
  }

  async function openCreateModal() {
    setError(null);
    try {
      setProjects(await listProjects());
      setShowCreateModal(true);
    } catch (err) {
      setError(apiDetail(err) || 'Fehler beim Laden der Projekte');
    }
  }

  async function handleRevoke(id: string) {
    if (!confirm('Möchtest du diesen Token wirklich unwiderruflich sperren?')) return;
    try {
      await revokeToken(id);
      await load();
    } catch (err) {
      setError(apiDetail(err) || 'Fehler beim Sperren des Tokens');
    }
  }

  function copyToClipboard(text: string) {
    navigator.clipboard.writeText(text);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  }

  function toggleScope(scope: string) {
    setSelectedScopes((prev) =>
      prev.includes(scope) ? prev.filter((s) => s !== scope) : [...prev, scope],
    );
  }

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight">API-Tokens</h1>
          <p className="text-sm text-muted-foreground">
            Persönliche Zugriffstoken für CLI, CI/CD-Pipelines und externe Integrationen.
          </p>
        </div>
        <Button onClick={() => void openCreateModal()}>
          <Plus className="mr-2 size-4" /> Neuer Token
        </Button>
      </div>

      {error && (
        <Alert variant="destructive">
          <AlertTitle>Fehler</AlertTitle>
          <AlertDescription className="flex items-center gap-3">
            {error}
            <Button size="sm" variant="outline" onClick={() => void load()}>Erneut versuchen</Button>
          </AlertDescription>
        </Alert>
      )}

      {createdSecret && (
        <Alert className="border-warning-border bg-warning-bg text-foreground">
          <AlertTriangle className="size-5 text-warning" />
          <AlertTitle className="font-semibold text-warning">Token erfolgreich erstellt!</AlertTitle>
          <AlertDescription className="space-y-3">
            <p className="text-sm">
              Kopiere deinen Token jetzt. Aus Sicherheitsgründen wird er{' '}
              <strong>nie wieder im Klartext angezeigt</strong>.
            </p>
            <div className="flex items-center gap-2">
              <code className="flex-1 rounded border bg-card p-2 font-mono text-sm break-all">
                {createdSecret}
              </code>
              <Button
                variant="outline"
                size="sm"
                onClick={() => copyToClipboard(createdSecret)}
                className="shrink-0"
              >
                {copied ? <Check className="size-4 text-green-600" /> : <Copy className="size-4" />}
                {copied ? 'Kopiert' : 'Kopieren'}
              </Button>
            </div>
            <Button
              variant="secondary"
              size="sm"
              onClick={() => setCreatedSecret(null)}
              className="mt-2"
            >
              Schließen
            </Button>
          </AlertDescription>
        </Alert>
      )}

      <div className="rounded-lg border border-border bg-card">
        {loading ? (
          <div className="p-8 text-center text-sm text-muted-foreground">Lade Tokens …</div>
        ) : tokens.length === 0 ? (
          <div className="p-8 text-center text-sm text-muted-foreground">
            Keine aktiven Tokens vorhanden. Erstelle einen Token für deine Skripte oder CI/CD.
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="border-b border-border bg-muted/50 text-xs font-semibold uppercase text-muted-foreground">
                <tr>
                  <th className="px-4 py-3">Name</th>
                  <th className="px-4 py-3">Präfix</th>
                  <th className="px-4 py-3">Berechtigungen (Scopes)</th>
                  <th className="px-4 py-3">Erstellt</th>
                  <th className="px-4 py-3">Gültig bis</th>
                  <th className="px-4 py-3 text-right">Aktionen</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {tokens.map((token) => (
                  <tr key={token.id} className="hover:bg-muted/30">
                    <td className="px-4 py-3 font-medium flex items-center gap-2">
                      <Key className="size-4 text-muted-foreground" />
                      {token.name}
                    </td>
                    <td className="px-4 py-3 font-mono text-xs text-muted-foreground">
                      {token.prefix}…
                    </td>
                    <td className="px-4 py-3">
                      <div className="flex flex-wrap gap-1">
                        {token.scopes.map((s) => (
                          <span
                            key={s}
                            className="rounded bg-secondary px-1.5 py-0.5 text-xs text-secondary-foreground"
                          >
                            {s}
                          </span>
                        ))}
                      </div>
                    </td>
                    <td className="px-4 py-3 text-muted-foreground">
                      {new Date(token.createdAt).toLocaleDateString('de-DE')}
                    </td>
                    <td className="px-4 py-3 text-muted-foreground">
                      {token.expiresAt
                        ? new Date(token.expiresAt).toLocaleDateString('de-DE')
                        : 'Unbegrenzt'}
                    </td>
                    <td className="px-4 py-3 text-right">
                      <Button
                        aria-label={`Token ${token.name} sperren`}
                        variant="ghost"
                        size="sm"
                        className="text-destructive hover:bg-destructive/10 hover:text-destructive"
                        onClick={() => handleRevoke(token.id)}
                      >
                        <Trash2 className="size-4" />
                      </Button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {showCreateModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="w-full max-w-md rounded-lg border border-border bg-card p-6 shadow-xl">
            <h2 className="text-lg font-semibold">Neuen API-Token erstellen</h2>
            <p className="mt-1 text-xs text-muted-foreground">
              Workflow-Freigaben sind aus Sicherheitsgründen für Tokens gesperrt (Fail-Closed).
            </p>
            <form onSubmit={handleCreate} className="mt-4 space-y-4">
              <div className="space-y-1.5">
                <Label htmlFor="token-name">Token Name</Label>
                <Input
                  id="token-name"
                  placeholder="z. B. GitHub Actions oder Jenkins"
                  required
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="token-expiry">Gültigkeit</Label>
                <select
                  id="token-expiry"
                  value={expiresInDays}
                  onChange={(e) => setExpiresInDays(Number(e.target.value))}
                  className="w-full rounded-md border border-input bg-background p-2 text-sm"
                >
                  <option value={30}>30 Tage</option>
                  <option value={60}>60 Tage</option>
                  <option value={90}>90 Tage</option>
                  <option value={365}>1 Jahr</option>
                  <option value={0}>Unbegrenzt</option>
                </select>
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="token-project">Projekt (für projektgebundene Scopes)</Label>
                <select
                  id="token-project"
                  value={tokenProjectId}
                  onChange={(e) => setTokenProjectId(e.target.value)}
                  className="w-full rounded-md border border-input bg-background p-2 text-sm"
                >
                  <option value="">Kein Projekt</option>
                  {projects.map((project) => (
                    <option key={project.id} value={project.id}>
                      {project.key} — {project.name}
                    </option>
                  ))}
                </select>
              </div>

              <div className="space-y-2">
                <Label>Berechtigungen (Scopes)</Label>
                <div className="space-y-1.5 max-h-40 overflow-y-auto rounded border border-border p-2">
                  {AVAILABLE_SCOPES.map((scope) => (
                    <label
                      key={scope.id}
                      className="flex items-center gap-2 text-sm cursor-pointer hover:bg-muted/50 p-1 rounded"
                    >
                      <input
                        type="checkbox"
                        checked={selectedScopes.includes(scope.id)}
                        onChange={() => toggleScope(scope.id)}
                        className="rounded border-input text-primary focus:ring-ring"
                      />
                      <span>{scope.label}</span>
                      <span className="ml-auto font-mono text-xs text-muted-foreground">
                        {scope.id}
                      </span>
                    </label>
                  ))}
                </div>
              </div>

              <div className="flex justify-end gap-2 pt-2">
                <Button
                  type="button"
                  variant="outline"
                  onClick={() => setShowCreateModal(false)}
                >
                  Abbrechen
                </Button>
                <Button type="submit" disabled={!name.trim() || selectedScopes.length === 0}>
                  Token generieren
                </Button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
