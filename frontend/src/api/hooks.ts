import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, unwrap } from './client';
import { getScoped } from './scopedQueries';
import type * as T from './types';

// ---- Übersicht ----
// Projektbezogene Abfragen: die Projekt-ID steht im Schlüssel, damit ein Projektwechsel nicht alte Daten zeigt.
export const useMyDay = (projectId?: string) =>
  useQuery({ queryKey: ['my-day', 'project', projectId ?? 'all'],
    queryFn: () => getScoped<T.MyDayView>('/api/my-day', { projectId }) });
export const useBoard = (filter: string, projectId?: string) =>
  useQuery({ queryKey: ['board', 'project', projectId ?? 'all', filter],
    queryFn: () => getScoped<T.BoardView>('/api/board', { filter, projectId }) });
export const useTimeline = (key: string) =>
  useQuery({ queryKey: ['timeline', key], queryFn: () => unwrap<T.TimelineEntry[]>(api.GET('/api/work-items/{key}/timeline', { params: { path: { key } } })) });

// ---- Tickets & Work-Items ----
export type TicketFilter = { type?: string; priority?: string; q?: string };
export const useOpenTickets = (f: TicketFilter) =>
  useQuery({ queryKey: ['tickets', f], queryFn: () => unwrap<T.TicketView[]>(api.GET('/api/tickets/open', { params: { query: f } })) });
export const useTicket = (key: string | undefined) =>
  useQuery({ queryKey: ['ticket', key], enabled: !!key,
    queryFn: () => unwrap<T.TicketDetail>(api.GET('/api/tickets/{key}', { params: { path: { key: key! } } })) });
export const useWorkItems = (projectId?: string) =>
  useQuery({ queryKey: ['work-items', 'project', projectId ?? 'all'],
    queryFn: () => getScoped<T.WorkItemView[]>('/api/work-items', { projectId }) });
export const useWorkItem = (key: string | undefined) =>
  useQuery({ queryKey: ['work-item', key], enabled: !!key,
    queryFn: () => unwrap<T.WorkItemView>(api.GET('/api/work-items/{key}', { params: { path: { key: key! } } })) });

export function useCreateFromTicket() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (ticketKey: string) => unwrap<T.WorkItemView>(api.POST('/api/work-items/from-ticket', { body: { ticketKey } })),
    onSuccess: () => qc.invalidateQueries(),
  });
}
export function useCreateTicket() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: { title: string; type: string; priority: string; description: string }) =>
      unwrap<T.TicketView>(api.POST('/api/tickets', { body })),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['tickets'] }),
  });
}
export function useMoveCard() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (v: { key: string; stage: T.Stage; reason?: string }) =>
      unwrap<T.WorkItemView>(api.PATCH('/api/work-items/{key}/stage', { params: { path: { key: v.key } }, body: { stage: v.stage, reason: v.reason } })),
    onSettled: () => qc.invalidateQueries(),
  });
}

// ---- Werkstatt ----
export function useStartWorkshop() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (key: string) => unwrap<T.SessionView>(api.POST('/api/work-items/{key}/workshop', { params: { path: { key } } })),
    onSuccess: (s) => qc.setQueryData(['session', s.id], s),
  });
}
export const useSession = (id: string | undefined) =>
  useQuery({ queryKey: ['session', id], enabled: !!id, refetchInterval: 5_000,
    queryFn: () => unwrap<T.SessionView>(api.GET('/api/workshops/{id}', { params: { path: { id: id! } } })) });
export function useChangeStep(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (step: T.Step) => unwrap<T.SessionView>(api.POST('/api/workshops/{id}/step', { params: { path: { id } }, body: { step } })),
    onSuccess: (s) => { qc.setQueryData(['session', id], s); qc.invalidateQueries({ queryKey: ['work-item'] }); },
  });
}
export function useEditDecision(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (v: { decisionId: string; text: string }) =>
      unwrap<T.DecisionView>(api.PATCH('/api/workshops/{id}/decisions/{decisionId}', { params: { path: { id, decisionId: v.decisionId } }, body: { text: v.text } })),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['session', id] }); qc.invalidateQueries({ queryKey: ['spec'] }); },
  });
}

// ---- Spec ----
export const useSpec = (key: string | undefined) =>
  useQuery({ queryKey: ['spec', key], retry: false, enabled: !!key,
    queryFn: () => unwrap<T.SpecView>(api.GET('/api/work-items/{key}/spec', { params: { path: { key: key! } } })) });
export const useSpecVersion = (vid: string | undefined) =>
  useQuery({ queryKey: ['spec-version', vid], enabled: !!vid,
    queryFn: () => unwrap<T.SpecView>(api.GET('/api/specs/{vid}', { params: { path: { vid: vid! } } })) });
export const useSpecFiles = (vid: string | undefined, enabled: boolean) =>
  useQuery({ queryKey: ['spec-files', vid], enabled: !!vid && enabled,
    queryFn: () => unwrap<T.RepoFile[]>(api.GET('/api/specs/{vid}/files', { params: { path: { vid: vid! } } })) });
export const useQuality = (vid: string | undefined) =>
  useQuery({ queryKey: ['quality', vid], enabled: !!vid,
    queryFn: () => unwrap<T.QualityReport>(api.GET('/api/specs/{vid}/quality', { params: { path: { vid: vid! } } })) });

function useSpecMutation<V>(fn: (v: V) => Promise<T.SpecView>) {
  const qc = useQueryClient();
  return useMutation({ mutationFn: fn, onSuccess: () => {
    qc.invalidateQueries({ queryKey: ['spec'] }); qc.invalidateQueries({ queryKey: ['spec-version'] });
    qc.invalidateQueries({ queryKey: ['quality'] }); qc.invalidateQueries({ queryKey: ['spec-files'] });
    qc.invalidateQueries({ queryKey: ['work-item'] }); qc.invalidateQueries({ queryKey: ['board'] });
    qc.invalidateQueries({ queryKey: ['workflows'] }); qc.invalidateQueries({ queryKey: ['workflow'] });
  } });
}
export type ScenarioInput = { requirementId: string; title: string; given: string; when: string; then: string };
export const useScenarioSave = (vid: string) => useSpecMutation((v: ScenarioInput & { id?: string }) => v.id
  ? unwrap<T.SpecView>(api.PUT('/api/specs/{vid}/scenarios/{sid}', { params: { path: { vid, sid: v.id } }, body: v }))
  : unwrap<T.SpecView>(api.POST('/api/specs/{vid}/scenarios', { params: { path: { vid } }, body: v })));
export const useScenarioDelete = (vid: string) => useSpecMutation((sid: string) =>
  unwrap<T.SpecView>(api.DELETE('/api/specs/{vid}/scenarios/{sid}', { params: { path: { vid, sid } } })));
export const useTaskSave = (vid: string) => useSpecMutation((v: { id?: string; text: string; done: boolean }) => v.id
  ? unwrap<T.SpecView>(api.PUT('/api/specs/{vid}/tasks/{tid}', { params: { path: { vid, tid: v.id } }, body: { text: v.text, done: v.done } }))
  : unwrap<T.SpecView>(api.POST('/api/specs/{vid}/tasks', { params: { path: { vid } }, body: { text: v.text, done: false } })));
export const useTaskDelete = (vid: string) => useSpecMutation((tid: string) =>
  unwrap<T.SpecView>(api.DELETE('/api/specs/{vid}/tasks/{tid}', { params: { path: { vid, tid } } })));
export const useSubmitSpec = (vid: string) => {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ confirmWarnings, overrideReason }: { confirmWarnings: boolean; overrideReason?: string }) =>
      unwrap<T.SpecView>(api.POST('/api/specs/{vid}/submit', { params: { path: { vid } }, body: { confirmWarnings, overrideReason } })),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['spec'] });
      qc.invalidateQueries({ queryKey: ['spec-version'] });
      qc.invalidateQueries({ queryKey: ['quality'] });
      qc.invalidateQueries({ queryKey: ['spec-files'] });
      qc.invalidateQueries({ queryKey: ['work-item'] });
      qc.invalidateQueries({ queryKey: ['board'] });
      qc.invalidateQueries({ queryKey: ['workflows'] });
      qc.invalidateQueries({ queryKey: ['workflow'] });
    },
  });
};

// ---- Freigabe ----
export const useReview = (vid: string | undefined) =>
  useQuery({ queryKey: ['review', vid], enabled: !!vid, refetchInterval: 5_000,
    queryFn: () => unwrap<T.ReviewView>(api.GET('/api/specs/{vid}/review', { params: { path: { vid: vid! } } })) });
function useReviewMutation<V>(fn: (v: V) => Promise<T.ReviewView>) {
  const qc = useQueryClient();
  return useMutation({ mutationFn: fn, onSuccess: () => qc.invalidateQueries() });
}
export const useComment = (vid: string) => useReviewMutation((v: { anchorType: string; anchorId?: string; text: string }) =>
  unwrap<T.ReviewView>(api.POST('/api/specs/{vid}/comments', { params: { path: { vid } }, body: v })));
export const useResolveComment = () => useReviewMutation((id: string) =>
  unwrap<T.ReviewView>(api.PATCH('/api/comments/{id}/resolve', { params: { path: { id } } })));

// ---- Workflow Engine & Stufe 2 ----
export * from './workflowHooks';
export * from './stufe2Hooks';
