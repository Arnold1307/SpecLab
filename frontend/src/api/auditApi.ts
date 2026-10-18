import { apiFetch } from './client';
import { toApiError } from './problem';
import type { AuditFilters, AuditPage, AuditVerification, ComplianceTrace } from './types';

function params(filters: AuditFilters, page?: number) {
  const search = new URLSearchParams();
  Object.entries(filters).forEach(([key, value]) => { if (value) search.set(key, value); });
  if (page !== undefined) search.set('page', String(page));
  return search.toString();
}

async function checked(path: string, init?: RequestInit) {
  const response = await apiFetch(path, init);
  if (!response.ok) throw toApiError(response, await response.json().catch(() => null));
  return response;
}

export async function listAudit(filters: AuditFilters, page = 0): Promise<AuditPage> {
  return (await checked(`/api/audit?${params(filters, page)}`)).json();
}
export async function verifyAudit(): Promise<AuditVerification> {
  return (await checked('/api/audit/verify', { method: 'POST' })).json();
}
export async function getTrace(key: string): Promise<ComplianceTrace> {
  return (await checked(`/api/compliance/trace/${encodeURIComponent(key)}`)).json();
}
async function download(path: string, filename: string) {
  const blob = await (await checked(path)).blob();
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url; anchor.download = filename; anchor.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
export const downloadAudit = (filters: AuditFilters) => download(`/api/audit/export/csv?${params(filters)}`, 'audit-log.csv');
export const downloadTrace = (key: string) => download(`/api/compliance/trace/${encodeURIComponent(key)}/export`, 'compliance-trace.md');
