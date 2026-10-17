import { useEffect, useState, type FormEvent } from 'react';
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { ApiError } from '@/api/problem';
import { usePersona } from '@/app/PersonaProvider';

type LoginError = { title: string; detail: string };

const UNKNOWN_ERROR: LoginError = {
  title: 'Anmeldung fehlgeschlagen',
  detail: 'Der Server ist gerade nicht erreichbar. Bitte erneut versuchen.',
};

export default function LoginPage() {
  const { login } = usePersona();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<LoginError | null>(null);
  const [accountsExist, setAccountsExist] = useState(true);

  useEffect(() => {
    // Also sets the XSRF-TOKEN cookie that the login POST needs.
    fetch('/api/auth/status')
      .then((r) => (r.ok ? r.json() : null))
      .then((s: { accountsExist?: boolean } | null) => { if (s?.accountsExist === false) setAccountsExist(false); })
      .catch(() => { /* Hinweis ist optional */ });
  }, []);

  async function submit(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await login(username.trim(), password);
    } catch (err) {
      setError(err instanceof ApiError ? { title: err.title, detail: err.detail } : UNKNOWN_ERROR);
      setPassword('');
    } finally {
      setBusy(false);
    }
  }

  return (
    <main id="main" className="flex min-h-screen items-center justify-center bg-background p-6">
      <form onSubmit={submit} aria-labelledby="login-title" className="flex w-full max-w-sm flex-col gap-4 rounded-lg border border-border bg-card p-6">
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
        <div className="flex flex-col gap-1.5">
          <Label htmlFor="login-username">Benutzername</Label>
          <Input id="login-username" autoComplete="username" required value={username} onChange={(e) => setUsername(e.target.value)} />
        </div>
        <div className="flex flex-col gap-1.5">
          <Label htmlFor="login-password">Passwort</Label>
          <Input id="login-password" type="password" autoComplete="current-password" required value={password} onChange={(e) => setPassword(e.target.value)} />
        </div>
        <Button type="submit" disabled={busy}>{busy ? 'Anmelden …' : 'Anmelden'}</Button>
      </form>
    </main>
  );
}
