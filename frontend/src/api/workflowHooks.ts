import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { workflowApi } from './workflowApi';
import type {
  ApprovePayload,
  CloneTemplatePayload,
  CreateTemplatePayload,
  StartWorkflowPayload,
  TransitionPayload,
} from './workflowTypes';

export const workflowKeys = {
  all: ['workflows'] as const,
  templates: () => [...workflowKeys.all, 'templates'] as const,
  template: (id: string) => [...workflowKeys.templates(), id] as const,
  status: (featureId: string) => [...workflowKeys.all, 'status', featureId] as const,
  history: (featureId: string) => [...workflowKeys.all, 'history', featureId] as const,
  pendingApprovals: (projectId?: string) => [...workflowKeys.all, 'pending', 'project', projectId ?? 'all'] as const,
  board: (filter: string, projectId?: string) =>
    [...workflowKeys.all, 'board', 'project', projectId ?? 'all', filter] as const,
};

export const useWorkflowTemplates = () =>
  useQuery({
    queryKey: workflowKeys.templates(),
    queryFn: () => workflowApi.getTemplates(),
  });

export const useWorkflowTemplate = (templateId: string | undefined) =>
  useQuery({
    queryKey: workflowKeys.template(templateId ?? ''),
    enabled: Boolean(templateId),
    queryFn: () => workflowApi.getTemplate(templateId!),
  });

export const useWorkflowStatus = (featureId: string | undefined) =>
  useQuery({
    queryKey: workflowKeys.status(featureId ?? ''),
    enabled: Boolean(featureId),
    queryFn: () => workflowApi.getWorkflowStatus(featureId!),
  });

export const useWorkflowHistory = (featureId: string | undefined) =>
  useQuery({
    queryKey: workflowKeys.history(featureId ?? ''),
    enabled: Boolean(featureId),
    queryFn: () => workflowApi.getWorkflowHistory(featureId!),
  });

export const usePendingApprovals = (projectId?: string) =>
  useQuery({
    queryKey: [...workflowKeys.pendingApprovals(projectId)],
    queryFn: () => workflowApi.getPendingApprovals(projectId),
  });

export const useWorkflowBoard = (
  filter: 'ALL' | 'AWAITING_ME' | 'BLOCKED' = 'ALL',
  projectId?: string,
) =>
  useQuery({
    queryKey: [...workflowKeys.board(filter, projectId)],
    queryFn: () => workflowApi.getWorkflowBoard(filter, projectId),
    placeholderData: keepPreviousData,
  });

export function useStartWorkflow() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ featureId, payload }: { featureId: string; payload: StartWorkflowPayload }) =>
      workflowApi.startWorkflow(featureId, payload),
    onSuccess: (_, vars) => {
      qc.invalidateQueries({ queryKey: workflowKeys.status(vars.featureId) });
      qc.invalidateQueries({ queryKey: workflowKeys.all });
    },
  });
}

export function useRecordApproval() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ featureId, payload }: { featureId: string; payload: ApprovePayload }) =>
      workflowApi.recordApproval(featureId, payload),
    onSuccess: (_, vars) => {
      qc.invalidateQueries({ queryKey: workflowKeys.status(vars.featureId) });
      qc.invalidateQueries({ queryKey: workflowKeys.history(vars.featureId) });
      qc.invalidateQueries({ queryKey: workflowKeys.all });
    },
  });
}

export function useTransitionWorkflow() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ featureId, payload }: { featureId: string; payload: TransitionPayload }) =>
      workflowApi.transitionWorkflow(featureId, payload),
    onSuccess: (_, vars) => {
      qc.invalidateQueries({ queryKey: workflowKeys.status(vars.featureId) });
      qc.invalidateQueries({ queryKey: workflowKeys.history(vars.featureId) });
      qc.invalidateQueries({ queryKey: workflowKeys.all });
    },
  });
}

export function useResubmitWorkflow() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (featureId: string) => workflowApi.resubmitWorkflow(featureId),
    onSuccess: (_, featureId) => {
      qc.invalidateQueries({ queryKey: workflowKeys.status(featureId) });
      qc.invalidateQueries({ queryKey: workflowKeys.history(featureId) });
      qc.invalidateQueries({ queryKey: workflowKeys.all });
    },
  });
}

export function useCreateWorkflowTemplate() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload: CreateTemplatePayload) => workflowApi.createTemplate(payload),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: workflowKeys.templates() });
    },
  });
}

export function useCloneWorkflowTemplate() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ templateId, payload }: { templateId: string; payload: CloneTemplatePayload }) =>
      workflowApi.cloneTemplate(templateId, payload),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: workflowKeys.templates() });
    },
  });
}
