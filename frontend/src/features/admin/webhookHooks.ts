import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  createWebhook,
  deleteWebhook,
  listWebhookDeliveries,
  listWebhooks,
  setWebhookEnabled,
} from '@/api/webhookApi';

export const WEBHOOKS_KEY = ['admin', 'webhooks'] as const;

export const useWebhooks = () => useQuery({ queryKey: WEBHOOKS_KEY, queryFn: listWebhooks });

export const useWebhookDeliveries = (id: string | null) =>
  useQuery({
    queryKey: ['admin', 'webhooks', id, 'deliveries'],
    queryFn: () => listWebhookDeliveries(id!),
    enabled: id !== null,
  });

export function useCreateWebhook() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: createWebhook,
    onSuccess: () => qc.invalidateQueries({ queryKey: WEBHOOKS_KEY }),
  });
}

export function useSetWebhookEnabled() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (v: { id: string; enabled: boolean }) => setWebhookEnabled(v.id, v.enabled),
    onSuccess: () => qc.invalidateQueries({ queryKey: WEBHOOKS_KEY }),
  });
}

export function useDeleteWebhook() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: deleteWebhook,
    onSuccess: () => qc.invalidateQueries({ queryKey: WEBHOOKS_KEY }),
  });
}
