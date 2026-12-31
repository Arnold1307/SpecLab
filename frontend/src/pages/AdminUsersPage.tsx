import { ErrorNote } from '@/shared/ErrorNote';
import { useState, type FormEvent } from 'react';
import { usePersona } from '@/app/personaContext';
import { ApiError } from '@/api/problem';
import { useAdminPersonas, useAdminUsers, useCreateAccount, useToggleAccountEnabled } from '@/features/admin/adminHooks';

const errorText = (e: unknown) => (e instanceof ApiError ? e.detail : 'Etwas ist schiefgelaufen. Bitte erneut versuchen.');
const field = 'rounded-lg border border-border bg-background px-3 py-2 text-sm';

export default function AdminUsersPage() {
  const { admin } = usePersona();
  if (!admin) return <p role="alert">Keine Berechtigung</p>;
  return <AdminUsers />;
}

function AdminUsers() {
  const users = useAdminUsers();
  const personas = useAdminPersonas();
  const create = useCreateAccount();
  const toggle = useToggleAccountEnabled();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [personaId, setPersonaId] = useState('');
  const [isAdmin, setIsAdmin] = useState(false);

  const submit = (e: FormEvent) => {
    e.preventDefault();
    create.mutate({ username, password, personaId, admin: isAdmin }, {
      onSuccess: () => { setUsername(''); setPassword(''); setPersonaId(''); setIsAdmin(false); },
    });
  };

  return (
    <div className="flex max-w-3xl flex-col gap-6">
      <h1 className="text-xl font-bold">Konten</h1>

      <section aria-labelledby="accounts-h" className="flex flex-col gap-2">
        <h2 id="accounts-h" className="font-semibold">Bestehende Konten</h2>
        {users.isError && <ErrorNote error={users.error} onRetry={() => void users.refetch()} />}
        {toggle.isError && <p role="alert">{errorText(toggle.error)}</p>}
        <ul className="flex flex-col gap-2">
          {(users.data ?? []).map((u) => (
            <li key={u.id} className="flex items-center gap-3 rounded-lg border border-border p-3 text-sm">
              <span className="flex-1">
                <strong>{u.username}</strong> · {u.personaId}{u.admin ? ' · Admin' : ''}{u.enabled ? '' : ' · deaktiviert'}
              </span>
              <button
                type="button"
                className="rounded-lg border border-border px-3 py-1"
                aria-label={`${u.enabled ? 'Deaktivieren' : 'Aktivieren'}: ${u.username}`}
                disabled={toggle.isPending}
                onClick={() => toggle.mutate({ id: u.id!, enabled: !u.enabled })}
              >
                {u.enabled ? 'Deaktivieren' : 'Aktivieren'}
              </button>
            </li>
          ))}
        </ul>
      </section>

      <form onSubmit={submit} aria-labelledby="create-h" className="flex flex-col gap-3">
        <h2 id="create-h" className="font-semibold">Neues Konto</h2>
        <label className="flex flex-col gap-1 text-sm">Benutzername
          <input className={field} value={username} onChange={(e) => setUsername(e.target.value)} required />
        </label>
        <label className="flex flex-col gap-1 text-sm">Passwort
          <input className={field} type="password" autoComplete="new-password" minLength={10} value={password}
            onChange={(e) => setPassword(e.target.value)} required aria-describedby="pw-hint" />
          <span id="pw-hint" className="text-xs text-muted-foreground">Mindestens 10 Zeichen</span>
        </label>
        <label className="flex flex-col gap-1 text-sm">Persona
          <select className={field} value={personaId} onChange={(e) => setPersonaId(e.target.value)} required>
            <option value="">Bitte wählen</option>
            {(personas.data ?? []).map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
          </select>
        </label>
        <label className="flex items-center gap-2 text-sm">
          <input type="checkbox" checked={isAdmin} onChange={(e) => setIsAdmin(e.target.checked)} /> Admin
        </label>
        {create.isError && <p role="alert" className="text-sm text-danger">{errorText(create.error)}</p>}
        <button type="submit" disabled={create.isPending}
          className="self-start rounded-lg bg-primary px-4 py-2 text-sm font-medium text-primary-foreground">
          Konto anlegen
        </button>
      </form>
    </div>
  );
}
