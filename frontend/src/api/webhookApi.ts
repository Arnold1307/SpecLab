import { apiFetch } from './client';
import { ApiError } from './problem';
import type { ProblemBody } from './problem';

export type WebhookSubscription = {
  id: string;
  name: string;
  url: string;
  eventTypes: string[];
  enabled: boolean;
  createdBy: string;
  createdAt: string;
};

export type WebhookDelivery = {
  id: string;
  eventType: string;
  status: 'PENDING' | 'SENDING' | 'DELIVERED' | 'REJECTED' | 'FAILED';
  attempts: number;
  lastStatus: number | null;
  lastError: string | null;
  createdAt: string;
  updatedAt: string;
};

export type CreatedWebhook = { subscription: WebhookSubscription; secret: string };

/** Ereignistypen, die ein Webhook abonnieren kann (Vertrag mit WebhookEventType im Backend). */
export const WEBHOOK_EVENT_TYPES: { value: string; label: string }[] = [
  { value: 'work-item.created', label: 'Arbeitspaket angelegt' },
  { value: 'stage.changed', label: 'Stufe gewechselt' },
  { value: 'spec.submitted', label: 'Spezifikation eingereicht' },
  { value: 'spec.approved', label: 'Spezifikation freigegeben' },
  { value: 'spec.released', label: 'Release erstellt' },
  { value: 'changes.requested', label: 'Änderungen angefordert' },
  { value: 'decisions.changed', label: 'Entscheidungen geändert' },
];

async function handleResponse<T>(res: Response): Promise<T> {
  if (!res.ok) {
    let errBody: ProblemBody | undefined;
    try {
      errBody = await res.json();
    } catch {
      // not JSON
    }
    throw new ApiError(
      res.status,
      errBody?.title ?? 'API-Fehler',
      errBody?.detail ?? `Anfrage fehlgeschlagen (${res.status})`,
      errBody?.fields,
    );
  }
  if (res.status === 204) return undefined as unknown as T;
  return res.json() as Promise<T>;
}

const json = (body: unknown): RequestInit => ({
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify(body),
});

export async function listWebhooks(): Promise<WebhookSubscription[]> {
  return handleResponse(await apiFetch('/api/admin/webhooks'));
}

export async function createWebhook(body: { name: string; url: string; eventTypes: string[] }): Promise<CreatedWebhook> {
  return handleResponse(await apiFetch('/api/admin/webhooks', { method: 'POST', ...json(body) }));
}

export async function setWebhookEnabled(id: string, enabled: boolean): Promise<WebhookSubscription> {
  return handleResponse(await apiFetch(`/api/admin/webhooks/${id}`, { method: 'PATCH', ...json({ enabled }) }));
}

export async function deleteWebhook(id: string): Promise<void> {
  return handleResponse(await apiFetch(`/api/admin/webhooks/${id}`, { method: 'DELETE' }));
}

export async function listWebhookDeliveries(id: string): Promise<WebhookDelivery[]> {
  return handleResponse(await apiFetch(`/api/admin/webhooks/${id}/deliveries`));
}
