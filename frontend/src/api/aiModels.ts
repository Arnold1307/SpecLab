import { useIsMutating, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch } from './client';
import { toApiError } from './problem';

export type AiPurpose = 'GRILL' | 'SPEC_GENERATE' | 'ASK' | 'RETRO' | 'TICKETS';
export type ModelRef = { provider: string; model: string };
export type AiModel = ModelRef & { label: string; capabilities: string[]; isDefault: boolean };

export async function aiRequest<T>(path: string, body?: unknown, method = 'POST'): Promise<T> {
  const response = await apiFetch(path, body === undefined ? { method } : {
    method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body),
  });
  if (!response.ok) throw toApiError(response, await response.json().catch(() => null));
  if (response.status === 204) return undefined as T;
  return response.json();
}

export function useAiModel(purpose: AiPurpose) {
  const client = useQueryClient();
  const catalog = useQuery({
    queryKey: ['ai-models', purpose],
    queryFn: () => aiRequest<AiModel[]>(`/api/ai/models?purpose=${purpose}`, undefined, 'GET'),
  });
  const selection = useQuery({
    queryKey: ['ai-model-selection', purpose],
    queryFn: () => aiRequest<ModelRef | null>(`/api/ai/models/selection/${purpose}`, undefined, 'GET'),
  });
  const save = useMutation({
    mutationKey: ['ai-model-selection', purpose],
    mutationFn: (ref: ModelRef) => aiRequest<ModelRef>(`/api/ai/models/selection/${purpose}`, ref, 'PUT'),
    onSuccess: (ref) => client.setQueryData(['ai-model-selection', purpose], ref),
  });
  return { catalog, selection, save };
}

export function useModelSelectionPending() {
  return useIsMutating({ mutationKey: ['ai-model-selection'] }) > 0;
}
