import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import {
  workflowKeys,
  useWorkflowTemplates,
  useWorkflowTemplate,
  useWorkflowStatus,
  useWorkflowHistory,
  usePendingApprovals,
  useWorkflowBoard,
  useStartWorkflow,
  useRecordApproval,
  useTransitionWorkflow,
  useResubmitWorkflow,
  useCreateWorkflowTemplate,
  useCloneWorkflowTemplate,
} from './workflowHooks';
import { workflowApi } from './workflowApi';

vi.mock('./workflowApi', () => ({
  workflowApi: {
    getTemplates: vi.fn(),
    getTemplate: vi.fn(),
    getWorkflowStatus: vi.fn(),
    getWorkflowHistory: vi.fn(),
    getPendingApprovals: vi.fn(),
    getWorkflowBoard: vi.fn(),
    startWorkflow: vi.fn(),
    recordApproval: vi.fn(),
    transitionWorkflow: vi.fn(),
    resubmitWorkflow: vi.fn(),
    createTemplate: vi.fn(),
    cloneTemplate: vi.fn(),
  },
}));

function createWrapper(queryClient: QueryClient) {
  return function Wrapper({ children }: { children: React.ReactNode }) {
    return <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>;
  };
}

describe('workflowHooks', () => {
  let queryClient: QueryClient;

  beforeEach(() => {
    vi.clearAllMocks();
    queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
    });
  });

  it('builds consistent query keys via workflowKeys', () => {
    expect(workflowKeys.all).toEqual(['workflows']);
    expect(workflowKeys.templates()).toEqual(['workflows', 'templates']);
    expect(workflowKeys.template('standard-approval')).toEqual(['workflows', 'templates', 'standard-approval']);
    expect(workflowKeys.status('PROJ-1')).toEqual(['workflows', 'status', 'PROJ-1']);
    expect(workflowKeys.history('PROJ-1')).toEqual(['workflows', 'history', 'PROJ-1']);
    expect(workflowKeys.pendingApprovals()).toEqual(['workflows', 'pending', 'project', 'all']);
    expect(workflowKeys.pendingApprovals('p-1')).toEqual(['workflows', 'pending', 'project', 'p-1']);
    expect(workflowKeys.board('ALL')).toEqual(['workflows', 'board', 'project', 'all', 'ALL']);
    expect(workflowKeys.board('ALL', 'p-1')).toEqual(['workflows', 'board', 'project', 'p-1', 'ALL']);
  });

  it('fetches templates, template details, status, history, pending approvals, and board', async () => {
    (workflowApi.getTemplates as any).mockResolvedValue([{ id: 't1', templateKey: 'standard-approval' }]);
    (workflowApi.getTemplate as any).mockResolvedValue({ id: 't1', templateKey: 'standard-approval' });
    (workflowApi.getWorkflowStatus as any).mockResolvedValue({ instanceId: 'i1', currentStage: 'draft' });
    (workflowApi.getWorkflowHistory as any).mockResolvedValue([{ id: 'e1', eventType: 'STAGE_ENTERED' }]);
    (workflowApi.getPendingApprovals as any).mockResolvedValue([{ instanceId: 'i1' }]);
    (workflowApi.getWorkflowBoard as any).mockResolvedValue({ columns: [], counts: { total: 0, awaitingMe: 0, blocked: 0 } });

    const wrapper = createWrapper(queryClient);

    const { result: templatesRes } = renderHook(() => useWorkflowTemplates(), { wrapper });
    await waitFor(() => expect(templatesRes.current.isSuccess).toBe(true));
    expect(workflowApi.getTemplates).toHaveBeenCalledTimes(1);

    const { result: templateRes } = renderHook(() => useWorkflowTemplate('standard-approval'), { wrapper });
    await waitFor(() => expect(templateRes.current.isSuccess).toBe(true));
    expect(workflowApi.getTemplate).toHaveBeenCalledWith('standard-approval');

    const { result: statusRes } = renderHook(() => useWorkflowStatus('PROJ-1'), { wrapper });
    await waitFor(() => expect(statusRes.current.isSuccess).toBe(true));
    expect(workflowApi.getWorkflowStatus).toHaveBeenCalledWith('PROJ-1');

    const { result: historyRes } = renderHook(() => useWorkflowHistory('PROJ-1'), { wrapper });
    await waitFor(() => expect(historyRes.current.isSuccess).toBe(true));
    expect(workflowApi.getWorkflowHistory).toHaveBeenCalledWith('PROJ-1');

    const { result: pendingRes } = renderHook(() => usePendingApprovals(), { wrapper });
    await waitFor(() => expect(pendingRes.current.isSuccess).toBe(true));
    expect(workflowApi.getPendingApprovals).toHaveBeenCalledWith(undefined);

    const { result: boardRes } = renderHook(() => useWorkflowBoard('BLOCKED', 'p-1'), { wrapper });
    await waitFor(() => expect(boardRes.current.isSuccess).toBe(true));
    expect(workflowApi.getWorkflowBoard).toHaveBeenCalledWith('BLOCKED', 'p-1');
  });

  it('executes workflow mutations and invalidates query cache', async () => {
    const invalidateSpy = vi.spyOn(queryClient, 'invalidateQueries');
    const wrapper = createWrapper(queryClient);

    (workflowApi.startWorkflow as any).mockResolvedValue({ instanceId: 'i1' });
    (workflowApi.recordApproval as any).mockResolvedValue({ instanceId: 'i1' });
    (workflowApi.transitionWorkflow as any).mockResolvedValue({ instanceId: 'i1' });
    (workflowApi.resubmitWorkflow as any).mockResolvedValue({ instanceId: 'i1' });
    (workflowApi.createTemplate as any).mockResolvedValue({ id: 't2' });
    (workflowApi.cloneTemplate as any).mockResolvedValue({ id: 't3' });

    const { result: startMut } = renderHook(() => useStartWorkflow(), { wrapper });
    await startMut.current.mutateAsync({ featureId: 'PROJ-1', payload: { templateKey: 'fast-track' } });
    expect(workflowApi.startWorkflow).toHaveBeenCalledWith('PROJ-1', { templateKey: 'fast-track' });

    const { result: approveMut } = renderHook(() => useRecordApproval(), { wrapper });
    await approveMut.current.mutateAsync({
      featureId: 'PROJ-1',
      payload: { decision: 'APPROVED', comment: 'LGTM' },
    });
    expect(workflowApi.recordApproval).toHaveBeenCalledWith('PROJ-1', {
      decision: 'APPROVED',
      comment: 'LGTM',
    });

    const { result: transitionMut } = renderHook(() => useTransitionWorkflow(), { wrapper });
    await transitionMut.current.mutateAsync({
      featureId: 'PROJ-1',
      payload: { targetStage: 'proposal', force: false },
    });
    expect(workflowApi.transitionWorkflow).toHaveBeenCalledWith('PROJ-1', {
      targetStage: 'proposal',
      force: false,
    });

    const { result: resubmitMut } = renderHook(() => useResubmitWorkflow(), { wrapper });
    await resubmitMut.current.mutateAsync('PROJ-1');
    expect(workflowApi.resubmitWorkflow).toHaveBeenCalledWith('PROJ-1');

    const { result: createTplMut } = renderHook(() => useCreateWorkflowTemplate(), { wrapper });
    await createTplMut.current.mutateAsync({
      templateKey: 'custom-1',
      name: 'Custom 1',
      version: '1.0',
      definition: JSON.stringify({ stages: [] }),
    });
    expect(workflowApi.createTemplate).toHaveBeenCalledTimes(1);

    const { result: cloneTplMut } = renderHook(() => useCloneWorkflowTemplate(), { wrapper });
    await cloneTplMut.current.mutateAsync({
      templateId: 'standard-approval',
      payload: { newTemplateKey: 'cloned-1', newName: 'Cloned 1' },
    });
    expect(workflowApi.cloneTemplate).toHaveBeenCalledWith('standard-approval', {
      newTemplateKey: 'cloned-1',
      newName: 'Cloned 1',
    });

    expect(invalidateSpy).toHaveBeenCalled();
  });
});
