import { useEffect, useState, type FormEvent } from 'react';
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { ApiError } from '@/api/problem';
import { usePersona } from '@/app/personaContext';
import { getSsoStatus } from '@/api/ssoApi';
import type { SsoProviderView } from '@/api/types';
import { LogIn } from 'lucide-react';
import { PageInfoButton } from '@/app/PageInfoButton';

type LoginError = { title: string; detail: string };

const UNKNOWN_ERROR: LoginError = {
  title: 'Anmeldung fehlgeschlagen',
  detail: 'Der Server ist gerade nicht erreichbar. Bitte erneut versuchen.',
};

const SSO_REJECTED: LoginError = {
  title: 'SSO-Anmeldung nicht möglich',
  detail: 'Für diese Anmeldung gibt es kein nutzbares Konto. Bitte wende dich an deine Administration.',
};

export default function LoginPage() {
  const { login } = usePersona();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<LoginError | null>(() =>
    new URLSearchParams(window.location.search).has('sso_error') ? SSO_REJECTED : null,
  );
  const [accountsExist, setAccountsExist] = useState(true);
  const [localLoginEnabled, setLocalLoginEnabled] = useState(true);
  const [ssoProviders, setSsoProviders] = useState<SsoProviderView[]>([]);

  useEffect(() => {
    // Also sets the XSRF-TOKEN cookie that the login POST needs.
    fetch('/api/auth/status')
      .then((r) => (r.ok ? r.json() : null))
      .then((s: { accountsExist?: boolean } | null) => {
        if (s?.accountsExist === false) setAccountsExist(false);
      })
      .catch(() => {
        /* Hinweis ist optional */
      });

    getSsoStatus()
      .then((res) => {
        setLocalLoginEnabled(res.localLoginEnabled);
        setSsoProviders(res.providers || []);
      })
      .catch(() => {
        /* SSO optional */
      });
  }, []);

  async function submit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await login(username.trim(), password);
    } catch (err) {
      setError(
        err instanceof ApiError
          ? { title: err.title, detail: err.detail }
          : UNKNOWN_ERROR,
      );
      setPassword('');
    } finally {
      setBusy(false);
    }
  }

  return (
    <main id="main" className="relative flex min-h-screen items-center justify-center bg-background p-6">
      <div className="fixed top-3 right-3 z-10">
        <PageInfoButton pathname="/login" />
      </div>
      <div className="flex w-full max-w-sm flex-col gap-4 rounded-lg border border-border bg-card p-6 shadow-sm">
        <h1 id="login-title" className="text-xl font-semibold">◆ SpecLab – Anmelden</h1>

        {!accountsExist && (
          <p role="note" className="rounded bg-open-bg px-3 py-2 text-sm text-open">
            Noch keine Konten angelegt. Das erste Admin-Konto wird beim Serverstart über SPECLAB_BOOTSTRAP_ADMIN_USERNAME eingerichtet.
          </p>
        )}

        {error && (
          <Alert variant="destructive">
            <AlertTitle>{error.title}</AlertTitle>
            <AlertDescription>{error.detail}</AlertDescription>
          </Alert>
        )}

        {ssoProviders.length > 0 && (
          <div className="flex flex-col gap-2">
            {ssoProviders.map((p) => (
              <a
                key={p.id}
                href={p.loginUrl}
                className="w-full flex items-center justify-center gap-2 rounded-lg border border-border bg-background px-3 py-2 text-sm font-medium hover:bg-muted"
              >
                <LogIn className="size-4" />
                Mit {p.name} anmelden
              </a>
            ))}
            <div className="relative my-2 text-center text-xs text-muted-foreground after:absolute after:inset-0 after:top-1/2 after:z-0 after:flex after:items-center after:border-t after:border-border">
              <span className="relative z-10 bg-card px-2">oder lokal anmelden</span>
            </div>
          </div>
        )}

        {!localLoginEnabled && (
          <div className="rounded border border-warning-border bg-warning-bg p-3 text-xs text-warning">
            <strong>Hinweis:</strong> Die lokale Anmeldung ist für reguläre Benutzer deaktiviert. Nur für Notfall-Administratoren.
          </div>
        )}

        <form onSubmit={submit} aria-labelledby="login-title" className="flex flex-col gap-4">
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="login-username">Benutzername</Label>
            <Input
              id="login-username"
              autoComplete="username"
              required
              value={username}
              onChange={(e) => setUsername(e.target.value)}
            />
          </div>
          <div className="flex flex-col gap-1.5">
            <Label htmlFor="login-password">Passwort</Label>
            <Input
              id="login-password"
              type="password"
              autoComplete="current-password"
              required
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
          </div>
          <Button type="submit" disabled={busy}>
            {busy ? 'Anmelden …' : 'Anmelden'}
          </Button>
        </form>
      </div>
    </main>
  );
}
