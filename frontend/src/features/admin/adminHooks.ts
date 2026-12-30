import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, unwrap } from '@/api/client';
import type { components } from '@/api/schema';

export type Account = components['schemas']['AccountView'];
export type CreateAccount = components['schemas']['CreateAccountRequest'];
export type PersonaOption = components['schemas']['PersonaView'];

export const ADMIN_USERS_KEY = ['admin', 'users'] as const;

export const useAdminUsers = () =>
  useQuery({ queryKey: ADMIN_USERS_KEY, queryFn: () => unwrap<Account[]>(api.GET('/api/admin/users')) });

export const useAdminPersonas = () =>
  useQuery({ queryKey: ['admin', 'personas'], queryFn: () => unwrap<PersonaOption[]>(api.GET('/api/personas')) });

export function useCreateAccount() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: CreateAccount) => unwrap<Account>(api.POST('/api/admin/users', { body })),
    onSuccess: () => qc.invalidateQueries({ queryKey: ADMIN_USERS_KEY }),
  });
}

export function useToggleAccountEnabled() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (v: { id: string; enabled: boolean }) =>
      unwrap<Account>(api.PATCH('/api/admin/users/{id}', { params: { path: { id: v.id } }, body: { enabled: v.enabled } })),
    onSuccess: () => qc.invalidateQueries({ queryKey: ADMIN_USERS_KEY }),
  });
}
