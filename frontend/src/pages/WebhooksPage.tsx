import { ErrorNote } from '@/shared/ErrorNote';
import { useState, type FormEvent } from 'react';
import { usePersona } from '@/app/personaContext';
import { ApiError } from '@/api/problem';
import { WEBHOOK_EVENT_TYPES, type CreatedWebhook, type WebhookSubscription } from '@/api/webhookApi';
import {
  useCreateWebhook,
  useDeleteWebhook,
  useSetWebhookEnabled,
  useWebhookDeliveries,
  useWebhooks,
} from '@/features/admin/webhookHooks';

const errorText = (e: unknown) => (e instanceof ApiError ? e.detail : 'Etwas ist schiefgelaufen. Bitte erneut versuchen.');
const field = 'rounded-lg border border-border bg-background px-3 py-2 text-sm';
const button = 'rounded-lg border border-border px-3 py-1 text-sm';

export default function WebhooksPage() {
  const { admin } = usePersona();
  if (!admin) return <p role="alert">Keine Berechtigung</p>;
  return <Webhooks />;
}

function Webhooks() {
  const list = useWebhooks();
  const [selected, setSelected] = useState<string | null>(null);
  const [confirmDelete, setConfirmDelete] = useState<string | null>(null);
  const [created, setCreated] = useState<CreatedWebhook | null>(null);
  const toggle = useSetWebhookEnabled();
  const remove = useDeleteWebhook();

  return (
    <div className="flex max-w-4xl flex-col gap-6">
      <h1 className="text-xl font-bold">Webhooks</h1>
      <p className="text-sm text-muted-foreground">
        SpecLab sendet bei ausgewählten Ereignissen eine signierte HTTP-POST-Nachricht an die Ziel-URL.
        Ziele müssen https verwenden und dürfen nicht auf interne Adressen zeigen.
      </p>

      {created && (
        <section role="status" aria-labelledby="secret-h" className="flex flex-col gap-2 rounded-lg border border-border p-3 text-sm">
          <h2 id="secret-h" className="font-semibold">Geheimnis für „{created.subscription.name}“</h2>
          <p>Das Geheimnis wird nur jetzt angezeigt. Es dient zur Prüfung der Signatur im Header <code>X-Speclab-Signature</code>.</p>
          <code className="break-all rounded bg-muted px-2 py-1">{created.secret}</code>
          <button type="button" className={`${button} self-start`} onClick={() => setCreated(null)}>Verstanden</button>
        </section>
      )}

      <section aria-labelledby="list-h" className="flex flex-col gap-2">
        <h2 id="list-h" className="font-semibold">Bestehende Webhooks</h2>
        {list.isError && <ErrorNote error={list.error} onRetry={() => void list.refetch()} />}
        {toggle.isError && <p role="alert">{errorText(toggle.error)}</p>}
        {remove.isError && <p role="alert">{errorText(remove.error)}</p>}
        {list.data?.length === 0 && <p className="text-sm text-muted-foreground">Noch keine Webhooks angelegt.</p>}
        <ul className="flex flex-col gap-2">
          {(list.data ?? []).map((w: WebhookSubscription) => (
            <li key={w.id} className="flex flex-col gap-2 rounded-lg border border-border p-3 text-sm">
              <div className="flex flex-wrap items-center gap-2">
                <span className="flex-1">
                  <strong>{w.name}</strong>{w.enabled ? '' : ' · deaktiviert'}
                  <br />
                  <span className="break-all text-muted-foreground">{w.url}</span>
                  <br />
                  <span className="text-muted-foreground">{w.eventTypes.join(', ')}</span>
                </span>
                <button type="button" className={button} aria-label={`Zustellungen: ${w.name}`}
                  onClick={() => setSelected(selected === w.id ? null : w.id)}>
                  Zustellungen
                </button>
                <button type="button" className={button} aria-label={`${w.enabled ? 'Deaktivieren' : 'Aktivieren'}: ${w.name}`}
                  disabled={toggle.isPending}
                  onClick={() => toggle.mutate({ id: w.id, enabled: !w.enabled })}>
                  {w.enabled ? 'Deaktivieren' : 'Aktivieren'}
                </button>
                {confirmDelete === w.id ? (
                  <button type="button" className={`${button} text-danger`} aria-label={`Löschen bestätigen: ${w.name}`}
                    disabled={remove.isPending}
                    onClick={() => remove.mutate(w.id, { onSuccess: () => { setConfirmDelete(null); if (selected === w.id) setSelected(null); } })}>
                    Wirklich löschen
                  </button>
                ) : (
                  <button type="button" className={button} aria-label={`Löschen: ${w.name}`}
                    onClick={() => setConfirmDelete(w.id)}>
                    Löschen
                  </button>
                )}
              </div>
              {selected === w.id && <Deliveries id={w.id} />}
            </li>
          ))}
        </ul>
      </section>

      <CreateForm onCreated={setCreated} />
    </div>
  );
}

function Deliveries({ id }: { id: string }) {
  const deliveries = useWebhookDeliveries(id);
  if (deliveries.isError) return <ErrorNote error={deliveries.error} onRetry={() => void deliveries.refetch()} />;
  if (deliveries.isPending) return <p className="text-muted-foreground">Lade Zustellungen …</p>;
  if (deliveries.data.length === 0) return <p className="text-muted-foreground">Noch keine Zustellungen.</p>;
  return (
    <table className="w-full text-left text-xs">
      <caption className="sr-only">Zustellungen</caption>
      <thead>
        <tr><th scope="col">Ereignis</th><th scope="col">Status</th><th scope="col">Versuche</th><th scope="col">HTTP</th><th scope="col">Fehler</th></tr>
      </thead>
      <tbody>
        {deliveries.data.map((d) => (
          <tr key={d.id} className="border-t border-border">
            <td>{d.eventType}</td>
            <td>{d.status}</td>
            <td>{d.attempts}</td>
            <td>{d.lastStatus ?? '–'}</td>
            <td>{d.lastError ?? '–'}</td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

function CreateForm({ onCreated }: { onCreated: (c: CreatedWebhook) => void }) {
  const create = useCreateWebhook();
  const [name, setName] = useState('');
  const [url, setUrl] = useState('');
  const [types, setTypes] = useState<string[]>([]);

  const toggleType = (value: string, on: boolean) =>
    setTypes((current) => (on ? [...current, value] : current.filter((t) => t !== value)));

  const submit = (e: FormEvent) => {
    e.preventDefault();
    create.mutate({ name, url, eventTypes: types }, {
      onSuccess: (result) => {
        onCreated(result);
        setName('');
        setUrl('');
        setTypes([]);
      },
    });
  };

  return (
    <form onSubmit={submit} aria-labelledby="create-webhook-h" className="flex flex-col gap-3">
      <h2 id="create-webhook-h" className="font-semibold">Neuer Webhook</h2>
      <label className="flex flex-col gap-1 text-sm">Name
        <input className={field} value={name} maxLength={100} onChange={(e) => setName(e.target.value)} required />
      </label>
      <label className="flex flex-col gap-1 text-sm">Ziel-URL (https)
        <input className={field} type="url" value={url} onChange={(e) => setUrl(e.target.value)} required
          placeholder="https://example.org/hooks/speclab" />
      </label>
      <fieldset className="flex flex-col gap-1 text-sm">
        <legend className="mb-1">Ereignisse</legend>
        {WEBHOOK_EVENT_TYPES.map((t) => (
          <label key={t.value} className="flex items-center gap-2">
            <input type="checkbox" checked={types.includes(t.value)}
              onChange={(e) => toggleType(t.value, e.target.checked)} />
            {t.label} <span className="text-xs text-muted-foreground">({t.value})</span>
          </label>
        ))}
      </fieldset>
      {create.isError && <p role="alert" className="text-sm text-danger">{errorText(create.error)}</p>}
      <button type="submit" disabled={create.isPending || types.length === 0}
        className="self-start rounded-lg bg-primary px-4 py-2 text-sm font-medium text-primary-foreground">
        Webhook anlegen
      </button>
    </form>
  );
}
