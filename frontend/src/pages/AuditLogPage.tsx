import { ErrorNote } from '@/shared/ErrorNote';
import { useState } from 'react';
import { useMutation, useQuery } from '@tanstack/react-query';
import { ShieldCheck, ShieldAlert } from 'lucide-react';
import { listAudit, verifyAudit, downloadAudit } from '@/api/auditApi';
import { listProjects } from '@/api/projectApi';
import type { AuditFilters } from '@/api/types';
import { usePersona } from '@/app/personaContext';

export default function AuditLogPage() {
  const { admin, auditor } = usePersona();
  const allowed = admin || auditor;
  const [filters, setFilters] = useState<AuditFilters>({});
  const [page, setPage] = useState(0);
  const [exportError, setExportError] = useState('');
  const entries = useQuery({ queryKey: ['audit', filters, page], queryFn: () => listAudit(filters, page), enabled: allowed });
  const projects = useQuery({ queryKey: ['projects'], queryFn: listProjects, enabled: allowed });
  const verification = useMutation({ mutationFn: verifyAudit });
  const update = (key: keyof AuditFilters, value: string) => { setFilters(f => ({ ...f, [key]: value })); setPage(0); };
  if (!allowed) return <p role="alert">Audit-Zugriff erfordert die Rolle Admin oder Auditor.</p>;
  const result = verification.data;
  return <div className="space-y-5">
    <header className="flex flex-wrap items-center justify-between gap-3">
      <h1 className="text-2xl font-semibold">Audit-Log</h1>
      <div className="flex gap-3">
        <button className="rounded border px-3 py-2" disabled={verification.isPending} onClick={() => verification.mutate()}>
          {verification.isPending ? 'Prüfung läuft …' : 'Kette prüfen'}
        </button>
        <button className="rounded border px-3 py-2" onClick={() => {
          setExportError(''); void downloadAudit(filters).catch((e: Error) => setExportError(e.message));
        }}>CSV exportieren</button>
      </div>
    </header>
    {result && <div role="status" className={`rounded border p-4 ${result.valid ? 'bg-success-bg' : 'bg-danger-bg'}`}>
      {result.valid ? <ShieldCheck aria-hidden /> : <ShieldAlert aria-hidden />}
      <p>{result.valid ? `Hash-Kette gültig · ${result.totalEntries} Einträge geprüft` : `Manipulation bei Sequenz #${result.firstCorruptedSeq}`}</p>
      {result.headHash && <code className="break-all text-xs">{result.headHash}</code>}
      {result.message && <p>{result.message}</p>}
    </div>}
    {entries.error && <ErrorNote error={entries.error} onRetry={() => void entries.refetch()} />}
    {verification.error && <ErrorNote error={verification.error} />}
    {exportError && <p role="alert">{exportError}</p>}
    <div className="flex flex-wrap gap-3">
      <label>Projekt<select className="ml-2 rounded border p-2" value={filters.projectId || ''} onChange={e => update('projectId', e.target.value)}>
        <option value="">Alle Projekte</option>{projects.data?.map(p => <option key={p.id} value={p.id}>{p.name}</option>)}
      </select></label>
      <label>Aktion<input className="ml-2 rounded border p-2" value={filters.action || ''} placeholder="z. B. AUTH_LOGIN_SUCCESS" onChange={e => update('action', e.target.value)} /></label>
      <label>Von<input className="ml-2 rounded border p-2" type="date" onChange={e => update('from', e.target.value ? `${e.target.value}T00:00:00Z` : '')} /></label>
      <label>Bis<input className="ml-2 rounded border p-2" type="date" onChange={e => update('to', e.target.value ? `${e.target.value}T23:59:59.999999Z` : '')} /></label>
    </div>
    {entries.isLoading && <p role="status">Audit-Einträge werden geladen …</p>}
    <div className="overflow-x-auto"><table className="w-full text-left text-sm">
      <caption className="sr-only">Audit-Ereignisse</caption>
      <thead><tr>{['Sequenz', 'Zeitpunkt (lokal)', 'Akteur', 'Art', 'Aktion', 'Ziel', 'Details'].map(h => <th className="border-b p-2" key={h}>{h}</th>)}</tr></thead>
      <tbody>{entries.data?.content.map(e => <tr key={e.seq} className={e.seq === result?.firstCorruptedSeq ? 'bg-danger-bg' : ''}>
        <td className="p-2">#{e.seq}</td><td className="p-2">{new Date(e.occurredAt).toLocaleString()}</td>
        <td className="p-2">{e.actorAccountId}</td><td className="p-2">{e.actorKind}</td><td className="p-2">{e.action}</td>
        <td className="p-2">{e.targetType}: {e.targetId}</td>
        <td className="p-2"><details><summary>Details #{e.seq}</summary><pre className="max-w-sm whitespace-pre-wrap break-all">{e.details}</pre><code className="break-all text-xs">{e.hash}</code></details></td>
      </tr>)}</tbody>
    </table></div>
    {entries.data?.content.length === 0 && <p>Keine Audit-Einträge für diese Filter.</p>}
    <div className="flex items-center gap-3">
      <button disabled={page === 0} onClick={() => setPage(p => p - 1)}>Zurück</button>
      <span>Seite {page + 1} von {Math.max(1, entries.data?.totalPages || 0)}</span>
      <button disabled={!entries.data || page + 1 >= entries.data.totalPages} onClick={() => setPage(p => p + 1)}>Weiter</button>
    </div>
  </div>;
}
