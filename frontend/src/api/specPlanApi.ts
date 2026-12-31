import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch } from './client';
import { toApiError } from './problem';
import type { components } from './schema';

/**
 * Hand-typed: the ticket plan, ticket creation and spec question endpoints are not in schema.d.ts yet
 * (regenerate with npm run api:gen once the backend runs). Mirrors SpecController and SpecQuestionController.
 */
export type TicketAction = 'CREATE' | 'UPDATE' | 'CLOSE' | 'UNCHANGED';

export interface PlanItem {
  requirementKey: string;
  title: string;
  scenarioTitles: string[];
  blockedBy: string[];
  action: TicketAction;
  ticketKey: string | null;
}

export interface TicketPlan {
  specVersionId: string;
  items: PlanItem[];
}

export interface SpecQuestion {
  id: string;
  specVersionId: string;
  text: string;
  askedBy: string;
  status: 'OPEN' | 'ANSWERED';
  answer: string | null;
  answeredBy: string | null;
}

async function parse<T>(response: Response, what: string): Promise<T> {
  if (!response.ok) {
    // Fachliche Meldung des Servers (z. B. „Zirkuläre Abhängigkeit …“) zeigen, sonst eine allgemeine.
    const body: unknown = await response.json().catch(() => null);
    if (body && typeof body === 'object' && 'detail' in body) throw toApiError(response, body);
    throw new Error(`${what} fehlgeschlagen (HTTP ${response.status})`);
  }
  return (await response.json()) as T;
}

const put = (path: string, body: unknown) =>
  apiFetch(path, { method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });

const post = (path: string, body: unknown) =>
  apiFetch(path, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });

export const fetchTicketPlan = async (vid: string) =>
  parse<TicketPlan>(await apiFetch(`/api/specs/${vid}/ticket-plan`), 'Ticket-Vorschau');
export const createTickets = async (vid: string) =>
  parse<PlanItem[]>(await post(`/api/specs/${vid}/tickets`, { confirm: true }), 'Ticket-Anlage');
export const fetchQuestions = async (vid: string) =>
  parse<SpecQuestion[]>(await apiFetch(`/api/specs/${vid}/questions`), 'Rückfragen');
export const askQuestion = async (vid: string, text: string) =>
  parse<SpecQuestion>(await post(`/api/specs/${vid}/questions`, { text }), 'Rückfrage');
export const answerQuestion = async (qid: string, answer: string) =>
  parse<SpecQuestion>(await post(`/api/spec-questions/${qid}/answer`, { answer }), 'Antwort');

export const useTicketPlan = (vid: string | undefined) =>
  useQuery({ queryKey: ['ticket-plan', vid], enabled: !!vid, queryFn: () => fetchTicketPlan(vid!) });

export function useCreateTickets(vid: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: () => createTickets(vid),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['ticket-plan', vid] }),
  });
}

export const useQuestions = (vid: string | undefined) =>
  useQuery({ queryKey: ['spec-questions', vid], enabled: !!vid, queryFn: () => fetchQuestions(vid!) });

export function useAskQuestion(vid: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (text: string) => askQuestion(vid, text),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['spec-questions', vid] }),
  });
}

export function useAnswerQuestion(vid: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: { id: string; answer: string }) => answerQuestion(input.id, input.answer),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['spec-questions', vid] }),
  });
}

/** Anforderung mit Schlüssel und Abhängigkeiten (aus der generierten API-Typisierung). */
export type RequirementDependencies = components['schemas']['RequirementView'];

export const setDependencies = async (vid: string, requirementId: string, dependsOn: string[]) =>
  parse<unknown>(await put(`/api/specs/${vid}/requirements/${requirementId}/dependencies`, { dependsOn }), 'Abhängigkeiten');

export function useSetDependencies(vid: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (input: { requirementId: string; dependsOn: string[] }) =>
      setDependencies(vid, input.requirementId, input.dependsOn),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['spec'] });
      void qc.invalidateQueries({ queryKey: ['ticket-plan', vid] });
    },
  });
}
