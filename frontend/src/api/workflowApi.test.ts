import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { workflowApi } from './workflowApi';
import { ApiError } from './problem';

describe('workflowApi', () => {
  const originalFetch = (globalThis as any).fetch;

  beforeEach(() => {
    vi.stubGlobal('fetch', vi.fn());
  });

  afterEach(() => {
    (globalThis as any).fetch = originalFetch;
    vi.restoreAllMocks();
  });

  it('fetches templates without X-Persona header', async () => {
    const mockTemplates = [
      {
        id: 't-1',
        templateKey: 'standard-approval',
        name: 'Standard Approval',
        version: '1.0',
        definition: '{}',
        createdAt: '2026-10-16T10:00:00Z',
      },
    ];

    ((globalThis as any).fetch as any).mockResolvedValueOnce(
      new Response(JSON.stringify(mockTemplates), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      })
    );

    const result = await workflowApi.getTemplates();
    expect(result).toEqual(mockTemplates);
    expect((globalThis as any).fetch).toHaveBeenCalledWith(
      '/api/workflows/templates',
      expect.objectContaining({
        headers: expect.any(Headers),
      })
    );
    const headers = vi.mocked(fetch).mock.calls[0][1]?.headers as Headers;
    expect(headers.has('X-Persona')).toBe(false);
  });

  it('fetches workflow status for a feature', async () => {
    const mockStatus = {
      instanceId: 'inst-1',
      workItemId: 'item-1',
      ticketKey: 'PROJ-123',
      title: 'Test Feature',
      templateKey: 'standard-approval',
      currentStage: 'draft',
      stageEnteredAt: '2026-10-16T10:00:00Z',
      stages: [],
      latestDecisions: [],
      paused: false,
      blocked: false,
      createdAt: '2026-10-16T10:00:00Z',
    };

    ((globalThis as any).fetch as any).mockResolvedValueOnce(
      new Response(JSON.stringify(mockStatus), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      })
    );

    const result = await workflowApi.getWorkflowStatus('PROJ-123');
    expect(result).toEqual(mockStatus);
    expect((globalThis as any).fetch).toHaveBeenCalledWith(
      '/api/features/PROJ-123/workflow',
      expect.any(Object)
    );
  });

  it('records an approval decision', async () => {
    const mockStatus = {
      instanceId: 'inst-1',
      workItemId: 'item-1',
      ticketKey: 'PROJ-123',
      title: 'Test Feature',
      templateKey: 'standard-approval',
      currentStage: 'proposal',
      stageEnteredAt: '2026-10-16T10:00:00Z',
      stages: [],
      latestDecisions: [],
      paused: false,
      blocked: false,
      createdAt: '2026-10-16T10:00:00Z',
    };

    ((globalThis as any).fetch as any).mockResolvedValueOnce(
      new Response(JSON.stringify(mockStatus), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      })
    );

    const result = await workflowApi.recordApproval('PROJ-123', {
      decision: 'APPROVED',
      comment: 'Looks great',
    });

    expect(result).toEqual(mockStatus);
    expect((globalThis as any).fetch).toHaveBeenCalledWith(
      '/api/features/PROJ-123/workflow/approve',
      expect.objectContaining({
        method: 'POST',
        body: JSON.stringify({ decision: 'APPROVED', comment: 'Looks great' }),
      })
    );
  });

  it('transitions stage', async () => {
    const mockStatus = {
      instanceId: 'inst-1',
      workItemId: 'item-1',
      ticketKey: 'PROJ-123',
      title: 'Test Feature',
      templateKey: 'standard-approval',
      currentStage: 'approved',
      stageEnteredAt: '2026-10-16T10:00:00Z',
      stages: [],
      latestDecisions: [],
      paused: false,
      blocked: false,
      createdAt: '2026-10-16T10:00:00Z',
    };

    ((globalThis as any).fetch as any).mockResolvedValueOnce(
      new Response(JSON.stringify(mockStatus), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      })
    );

    const result = await workflowApi.transitionWorkflow('PROJ-123', {
      targetStage: 'approved',
      force: true,
      reason: 'Urgent',
    });

    expect(result).toEqual(mockStatus);
    expect((globalThis as any).fetch).toHaveBeenCalledWith(
      '/api/features/PROJ-123/workflow/transition',
      expect.objectContaining({
        method: 'POST',
        body: JSON.stringify({ targetStage: 'approved', force: true, reason: 'Urgent' }),
      })
    );
  });

  it('fetches workflow board with filter', async () => {
    const mockBoard = {
      columns: [],
      counts: { total: 0, awaitingMe: 0, blocked: 0 },
    };

    ((globalThis as any).fetch as any).mockResolvedValueOnce(
      new Response(JSON.stringify(mockBoard), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      })
    );

    const result = await workflowApi.getWorkflowBoard('AWAITING_ME');
    expect(result).toEqual(mockBoard);
    expect((globalThis as any).fetch).toHaveBeenCalledWith(
      '/api/workflows/board?filter=AWAITING_ME',
      expect.any(Object)
    );
  });

  it('throws ApiError on HTTP 404', async () => {
    ((globalThis as any).fetch as any).mockResolvedValueOnce(
      new Response(JSON.stringify({ detail: 'Workflow instance not found' }), {
        status: 404,
        headers: { 'Content-Type': 'application/json' },
      })
    );

    await expect(workflowApi.getWorkflowStatus('PROJ-999')).rejects.toThrow(ApiError);
  });
});
