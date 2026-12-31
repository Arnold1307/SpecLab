import { ErrorNote } from '@/shared/ErrorNote';
import { useState } from 'react';
import { useParams } from 'react-router';
import { useQuery } from '@tanstack/react-query';
import { getTrace, downloadTrace } from '@/api/auditApi';
import { usePersona } from '@/app/personaContext';

export default function ComplianceTraceTab() {
  const { key = '' } = useParams();
  const { admin, auditor } = usePersona();
  const [exportError, setExportError] = useState('');
  const { data: trace, error, isLoading, refetch } = useQuery({ queryKey: ['compliance-trace', key], queryFn: () => getTrace(key), enabled: (admin || auditor) && !!key });
  if (!admin && !auditor) return <p role="alert">Compliance-Zugriff erfordert die Rolle Admin oder Auditor.</p>;
  if (error) return <ErrorNote error={error} onRetry={() => void refetch()} />;
  if (isLoading || !trace) return <p role="status">Trace wird geladen …</p>;
  return <section className="space-y-5">
    <header className="flex flex-wrap justify-between gap-3"><h2 className="text-xl font-semibold">Compliance & Trace</h2>
      <button className="rounded border px-3 py-2" onClick={() => { setExportError(''); void downloadTrace(key).catch((e: Error) => setExportError(e.message)); }}>Trace herunterladen</button>
    </header>
    {exportError && <p role="alert">{exportError}</p>}
    <div className="rounded border p-3"><p>Bericht vom {new Date(trace.generatedAt).toLocaleString()}</p>
      <p className="text-sm">Audit-Kopf-Hash</p><code className="break-all text-xs">{trace.auditHeadHash}</code>
    </div>
    <div className="rounded border p-3"><h3 className="font-semibold">Nachweislücken</h3>
      {trace.gaps.length === 0 ? <p>Keine Lücken festgestellt.</p> : <ul className="space-y-2">{trace.gaps.map(g => <li key={g.code} className={g.severity === 'CRITICAL' ? 'text-danger' : ''}><strong>{g.severity}</strong>: {g.message}</li>)}</ul>}
    </div>
    <ol className="space-y-4 border-l-2 border-primary pl-5">
      <li><h3 className="font-semibold">Ticket</h3><p>{trace.workItem.key} · {trace.workItem.title} · {trace.workItem.ticketStatus}</p></li>
      <li><h3 className="font-semibold">Workshop-Entscheidungen</h3>{trace.workshopDecisions.length ? trace.workshopDecisions.map(d => <p key={d.id}>{d.topic}: {d.text} ({d.status})</p>) : <p>Keine Entscheidungen dokumentiert.</p>}
        <details><summary>Fragen und Antworten</summary>{trace.workshopTranscript.map(m => <p className="whitespace-pre-wrap" key={m.seq}>{m.personaName || m.sender}: {m.content}</p>)}</details>
      </li>
      <li><h3 className="font-semibold">Spezifikationen</h3>{trace.specVersions.length ? trace.specVersions.map(s => <p key={s.id}>v{s.versionNo} · {s.status} · {new Date(s.createdAt).toLocaleString()} {s.mergeRequestRef && `· MR ${s.mergeRequestRef}`}</p>) : <p>Keine Versionen dokumentiert.</p>}
        {trace.specProvenance.map(v => <details key={v.specVersionId}><summary>Inhaltsdiff v{v.versionNo} · Autor: {v.authorName || 'nicht dokumentiert'}</summary>
          <p className="break-all text-xs">Inhalts-Hash: {v.contentHash}</p><pre className="overflow-auto whitespace-pre-wrap text-xs">{v.diff || 'Keine Inhaltsänderungen.'}</pre>
        </details>)}
      </li>
      <li><h3 className="font-semibold">Freigaben</h3>{trace.approvals.map((a, i) => <p key={i}>v{a.versionNo} · {a.approval.personaName} · {a.approval.role} · {a.approval.verdict} · {new Date(a.approval.at).toLocaleString()}</p>)}
        {trace.auditEvents.filter(e => e.action.startsWith('GATE_')).map(e => <p key={e.seq}>{e.actorAccountId} · {e.action} · {new Date(e.occurredAt).toLocaleString()} · {e.details}</p>)}
        {!trace.approvals.length && !trace.auditEvents.some(e => e.action.startsWith('GATE_')) && <p>Keine Freigaben dokumentiert.</p>}
      </li>
      <li><h3 className="font-semibold">Release</h3>{trace.release ? <p>{trace.release.status} · Produktion: {trace.release.deployedToProdAt || 'nicht dokumentiert'} · Commit: {trace.release.mergeCommitSha || 'nicht dokumentiert'}</p> : <p>Kein Release-Nachweis vorhanden.</p>}</li>
    </ol>
    <details><summary>Stufenhistorie</summary>{trace.transitions.map((t, i) => <p key={i}>{new Date(t.at).toLocaleString()} · {t.from} → {t.to} · {t.personaId || 'System'}</p>)}</details>
  </section>;
}
