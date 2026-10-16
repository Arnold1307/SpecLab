import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, unwrap } from './client';
import type * as T from './types';

// ---- Übersicht ----
export const useMyDay = () => useQuery({ queryKey: ['my-day'], queryFn: () => unwrap<T.MyDayView>(api.GET('/api/my-day')) });
export const useBoard = (filter: string) =>
  useQuery({ queryKey: ['board', filter], queryFn: () => unwrap<T.BoardView>(api.GET('/api/board', { params: { query: { filter } } })) });
export const useTimeline = (key: string) =>
  useQuery({ queryKey: ['timeline', key], queryFn: () => unwrap<T.TimelineEntry[]>(api.GET('/api/work-items/{key}/timeline', { params: { path: { key } } })) });

// ---- Tickets & Work-Items ----
export type TicketFilter = { type?: string; priority?: string; q?: string };
export const useOpenTickets = (f: TicketFilter) =>
  useQuery({ queryKey: ['tickets', f], queryFn: () => unwrap<T.TicketView[]>(api.GET('/api/tickets/open', { params: { query: f } })) });
export const useTicket = (key: string | undefined) =>
  useQuery({ queryKey: ['ticket', key], enabled: !!key,
    queryFn: () => unwrap<T.TicketDetail>(api.GET('/api/tickets/{key}', { params: { path: { key: key! } } })) });
export const useWorkItem = (key: string) =>
  useQuery({ queryKey: ['work-item', key], queryFn: () => unwrap<T.WorkItemView>(api.GET('/api/work-items/{key}', { params: { path: { key } } })) });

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
export function useDeleteDecision(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (decisionId: string) =>
      unwrap<void>(api.DELETE('/api/workshops/{id}/decisions/{decisionId}', { params: { path: { id, decisionId } } })),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['session', id] }); qc.invalidateQueries({ queryKey: ['spec'] }); },
  });
}
export function useSendMessage(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (text: string) =>
      unwrap<T.TurnResult>(api.POST('/api/workshops/{id}/messages', { params: { path: { id } }, body: { text } })),
    onSuccess: (turn) => {
      qc.invalidateQueries({ queryKey: ['session', id] });
      qc.invalidateQueries({ queryKey: ['spec'] });
      return turn;
    },
  });
}
export function useGenerateSpec(id: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: () => unwrap<T.SpecView>(api.POST('/api/workshops/{id}/generate-spec', { params: { path: { id } } })),
    onSuccess: () => qc.invalidateQueries(),
  });
}

// ---- Spec ----
export const useSpec = (key: string) =>
  useQuery({ queryKey: ['spec', key], queryFn: () => unwrap<T.SpecView>(api.GET('/api/work-items/{key}/spec', { params: { path: { key } } })) });
export const useQualityReport = (vid: string) =>
  useQuery({ queryKey: ['quality', vid], queryFn: () => unwrap<T.QualityReport>(api.GET('/api/specs/{vid}/quality', { params: { path: { vid } } })) });
export function useUpdateSpec(vid: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (markdown: string) => unwrap<T.SpecView>(api.PUT('/api/specs/{vid}', { params: { path: { vid } }, body: { markdown } })),
    onSuccess: () => qc.invalidateQueries(),
  });
}
export function useSubmitSpec(vid: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: () => unwrap<T.SpecView>(api.POST('/api/specs/{vid}/submit', { params: { path: { vid } } })),
    onSuccess: () => qc.invalidateQueries(),
  });
}

// ---- Review ----
export const useReview = (vid: string) =>
  useQuery({ queryKey: ['review', vid], queryFn: () => unwrap<T.ReviewView>(api.GET('/api/specs/{vid}/review', { params: { path: { vid } } })) });
function useReviewMutation<V, R>(fn: (v: V) => Promise<R>) {
  const qc = useQueryClient();
  return useMutation({ mutationFn: fn, onSuccess: () => qc.invalidateQueries() });
}
export const useComment = (vid: string) => useReviewMutation((v: { anchorType: string; anchorId?: string; text: string }) =>
  unwrap<T.ReviewView>(api.POST('/api/specs/{vid}/comments', { params: { path: { vid } }, body: v })));
export const useResolveComment = () => useReviewMutation((id: string) =>
  unwrap<T.ReviewView>(api.PATCH('/api/comments/{id}/resolve', { params: { path: { id } } })));
export const useDecide = (vid: string) => useReviewMutation((v: { verdict: 'APPROVED' | 'CHANGES_REQUESTED'; comment?: string }) =>
  unwrap<T.ReviewView>(api.POST('/api/specs/{vid}/approvals', { params: { path: { vid } }, body: v })));

// ---- Demo ----
export const useDemoStatus = () => useQuery({ queryKey: ['demo-status'], queryFn: () => unwrap<T.DemoStatus>(api.GET('/api/demo/status')) });
export function useResetDemo() {
  const qc = useQueryClient();
  return useMutation({ mutationFn: () => unwrap<void>(api.POST('/api/demo/reset')), onSuccess: () => qc.invalidateQueries() });
}

// ---- Workflow Engine ----
export * from './workflowHooks';
