import { ErrorNote } from '@/shared/ErrorNote';
import { apiDetail } from '@/api/problem';
import { useEffect, useState, type FormEvent } from 'react';
import {
  BookOpen,
  FileText,
  Trash2,
  Upload,
  GitPullRequest,
  GitCommit,
  Rocket,
  ChevronDown,
  ChevronUp,
  Inbox,
  Check,
  X,
  PlusCircle,
} from 'lucide-react';
import ReactMarkdown from 'react-markdown';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert';
import { Badge } from '@/components/ui/badge';
import { useProject } from '@/app/projectContext';
import {
  listKnowledge,
  listReleasedSpecs,
  listProposals,
  createProposal,
  acceptProposal,
  rejectProposal,
  getKnowledge,
  addKnowledgeText,
  uploadKnowledgeFile,
  deleteKnowledge,
  type KnowledgeView,
  type ReleasedSpecView,
  type KnowledgeKind,
} from '@/api/knowledgeApi';
import { cn } from '@/lib/utils';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { getProject } from '@/api/projectApi';
import { usePersona } from '@/app/personaContext';
import { useSearchParams } from 'react-router';

export default function KnowledgePage() {
  const { activeProject } = useProject();
  const [params] = useSearchParams();
  if (params.get('projectId') && params.get('projectId') !== activeProject?.id) return <p role="alert">Dieser Wissenslink gehört zu einem anderen Projekt. Wähle das passende Projekt aus.</p>;
  return <ProjectKnowledge key={activeProject?.id ?? 'none'} />;
}

function ProjectKnowledge() {
  const { activeProject } = useProject();
  const [params] = useSearchParams();
  const queryClient = useQueryClient();
  const projectId = activeProject?.id ?? null;
  const { admin } = usePersona();
  const membership = useQuery({ queryKey: ['project-detail', projectId], enabled: !!projectId,
    queryFn: () => getProject(projectId!),
  });
  const roles = membership.data?.myRoles ?? [];
  const canCurate = admin || roles.some((role) => ['PROJECT_ADMIN', 'PO', 'BA', 'RE'].includes(role));
  const canReview = (kind: KnowledgeKind) => canCurate || (roles.includes('DEV') && ['STANDARD', 'DECISION'].includes(kind));

  const [activeTab, setActiveTab] = useState<'sources' | 'specs' | 'proposals'>(params.get('tab') === 'proposals' ? 'proposals' : 'sources');
  const [sources, setSources] = useState<KnowledgeView[]>([]);
  const [proposals, setProposals] = useState<KnowledgeView[]>([]);
  const [releasedSpecs, setReleasedSpecs] = useState<ReleasedSpecView[]>([]);
  const [loading, setLoading] = useState(projectId !== null);
  const [error, setError] = useState<string | null>(null);
  // Project switch: reset loading and error while rendering, not in an effect.
  const [loadedProjectId, setLoadedProjectId] = useState(projectId);
  if (projectId !== loadedProjectId) {
    setLoadedProjectId(projectId);
    setLoading(projectId !== null);
    setError(null);
  }

  // New text source state
  const [title, setTitle] = useState('');
  const [content, setContent] = useState('');
  const [file, setFile] = useState<File | null>(null);
  const [saving, setSaving] = useState(false);

  // New proposal form state
  const [propTitle, setPropTitle] = useState('');
  const [propKind, setPropKind] = useState<KnowledgeKind>('STANDARD');
  const [propContent, setPropContent] = useState('');
  const [savingProp, setSavingProp] = useState(false);
  const [reviewing, setReviewing] = useState(false);
  const [proposalEdits, setProposalEdits] = useState<Record<string, { title: string; content: string }>>({});

  // Cache for spec markdown previews by spec source ID
  const [expandedSpecId, setExpandedSpecId] = useState<string | null>(null);
  const [specPreviews, setSpecPreviews] = useState<Record<string, string>>({});
  const [loadingPreview, setLoadingPreview] = useState(false);

  async function load(id: string) {
    setLoading(true);
    setError(null);
    try {
      const [kList, sList, pList] = await Promise.all([
        listKnowledge(id),
        listReleasedSpecs(id),
        listProposals(id),
      ]);
      setSources(kList);
      setReleasedSpecs(sList);
      setProposals(pList);
    } catch (err) {
      setError(apiDetail(err) || 'Wissensquellen konnten nicht geladen werden.');
    } finally {
      setLoading(false);
    }
  }

  // Initial load for the active project in promise callbacks; load() stays for actions that reload.
  useEffect(() => {
    if (!projectId) return;
    let active = true;
    Promise.all([listKnowledge(projectId), listReleasedSpecs(projectId), listProposals(projectId)])
      .then(([kList, sList, pList]) => {
        if (!active) return;
        setSources(kList);
        setReleasedSpecs(sList);
        setProposals(pList);
      })
      .catch((err) => { if (active) setError(apiDetail(err) || 'Wissensquellen konnten nicht geladen werden.'); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [projectId]);

  async function handleAddText(e: FormEvent) {
    e.preventDefault();
    if (!projectId) return;
    setSaving(true);
    setError(null);
    try {
      await addKnowledgeText(projectId, { title: title.trim(), content: content.trim() });
      setTitle('');
      setContent('');
      await load(projectId);
    } catch (err) {
      setError(apiDetail(err) || 'Die Quelle konnte nicht gespeichert werden.');
    } finally {
      setSaving(false);
    }
  }

  async function handleUpload(e: FormEvent) {
    e.preventDefault();
    if (!projectId || !file) return;
    setSaving(true);
    setError(null);
    try {
      await uploadKnowledgeFile(projectId, file);
      setFile(null);
      await load(projectId);
    } catch (err) {
      setError(apiDetail(err) || 'Die Datei konnte nicht hochgeladen werden.');
    } finally {
      setSaving(false);
    }
  }

  async function handleCreateProposal(e: FormEvent) {
    e.preventDefault();
    if (!projectId) return;
    setSavingProp(true);
    setError(null);
    try {
      await createProposal(projectId, {
        title: propTitle.trim(),
        kind: propKind,
        content: propContent.trim(),
      });
      setPropTitle('');
      setPropContent('');
      await load(projectId);
    } catch (err) {
      setError(apiDetail(err) || 'Vorschlag konnte nicht eingereicht werden.');
    } finally {
      setSavingProp(false);
    }
  }

  async function handleAcceptProposal(id: string, body?: { title: string; content: string }) {
    if (!projectId || reviewing) return;
    setReviewing(true);
    setError(null);
    try {
      await acceptProposal(projectId, id, body);
      await queryClient.invalidateQueries({ queryKey: ['knowledge-detail', projectId, id] });
      await load(projectId);
    } catch (err) {
      setError(apiDetail(err) || 'Vorschlag konnte nicht angenommen werden (fehlende Berechtigung).');
    } finally {
      setReviewing(false);
    }
  }

  async function handleRejectProposal(id: string) {
    if (!projectId || reviewing) return;
    setReviewing(true);
    setError(null);
    try {
      await rejectProposal(projectId, id);
      queryClient.removeQueries({ queryKey: ['knowledge-detail', projectId, id] });
      await load(projectId);
    } catch (err) {
      setError(apiDetail(err) || 'Vorschlag konnte nicht abgelehnt werden.');
    } finally {
      setReviewing(false);
    }
  }

  async function handleDelete(id: string) {
    if (!projectId) return;
    setError(null);
    try {
      await deleteKnowledge(projectId, id);
      await load(projectId);
    } catch (err) {
      setError(apiDetail(err) || 'Die Quelle konnte nicht gelöscht werden.');
    }
  }

  async function toggleSpecPreview(specId: string) {
    if (expandedSpecId === specId) {
      setExpandedSpecId(null);
      return;
    }
    setExpandedSpecId(specId);
    if (!specPreviews[specId] && projectId) {
      setLoadingPreview(true);
      try {
        const detail = await getKnowledge(projectId, specId);
        setSpecPreviews((prev) => ({ ...prev, [specId]: detail.content }));
      } catch (err) {
        setError(apiDetail(err) || 'Vorschau der Spec konnte nicht geladen werden.');
      } finally {
        setLoadingPreview(false);
      }
    }
  }

  if (!projectId) {
    return (
      <div className="p-6">
        <h1 className="text-xl font-semibold">Wissensbasis</h1>
        <p className="mt-2 text-sm text-muted-foreground">Kein Projekt ausgewählt.</p>
      </div>
    );
  }

  // Für den "Dokumente & Texte"-Tab zeigen wir manuelle Texte und Datei-Uploads
  const manualSources = sources.filter((s) => s.kind !== 'SPEC' && s.status !== 'PROPOSED');

  const kindBadgeClass = (kind: KnowledgeKind) => {
    switch (kind) {
      case 'STANDARD':
        return 'bg-purple-500/15 text-purple-700 dark:text-purple-300 border-purple-500/30';
      case 'DECISION':
        return 'bg-amber-500/15 text-amber-700 dark:text-amber-300 border-amber-500/30';
      case 'GLOSSARY':
        return 'bg-emerald-500/15 text-emerald-700 dark:text-emerald-300 border-emerald-500/30';
      case 'SPEC':
        return 'bg-blue-500/15 text-blue-700 dark:text-blue-300 border-blue-500/30';
      case 'RETRO':
        return 'bg-cyan-500/15 text-cyan-700 dark:text-cyan-300 border-cyan-500/30';
      case 'REPO_DOC':
        return 'bg-slate-500/15 text-slate-700 dark:text-slate-300 border-slate-500/30';
      default:
        return 'bg-muted text-muted-foreground';
    }
  };

  return (
    <div className="mx-auto max-w-3xl space-y-6 p-6">
      <header className="space-y-1">
        <h1 className="flex items-center gap-2 text-xl font-semibold">
          <BookOpen className="size-5" aria-hidden /> Wissensbasis 2.0
        </h1>
        <p className="text-sm text-muted-foreground">
          Texte, Dokumente, Standards und freigegebene Specs zu {activeProject?.name}. Nur angenommene Quellen fließen in KI-Prompts ein.
        </p>
      </header>

      {error && (
        <Alert variant="destructive">
          <AlertTitle>Fehler</AlertTitle>
          <AlertDescription>{error}</AlertDescription>
        </Alert>
      )}

      {/* Tabs zur Navigation */}
      <div className="flex border-b border-border gap-4" role="tablist" aria-label="Wissensbasis Bereiche">
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'sources'}
          onClick={() => setActiveTab('sources')}
          className={cn(
            'pb-2 text-sm font-medium border-b-2 -mb-px transition-colors',
            activeTab === 'sources'
              ? 'border-primary text-primary'
              : 'border-transparent text-muted-foreground hover:text-foreground'
          )}
        >
          Dokumente &amp; Texte ({manualSources.length})
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'specs'}
          onClick={() => setActiveTab('specs')}
          className={cn(
            'pb-2 text-sm font-medium border-b-2 -mb-px transition-colors',
            activeTab === 'specs'
              ? 'border-primary text-primary'
              : 'border-transparent text-muted-foreground hover:text-foreground'
          )}
        >
          Freigegebene Specs ({releasedSpecs.length})
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeTab === 'proposals'}
          onClick={() => setActiveTab('proposals')}
          className={cn(
            'pb-2 text-sm font-medium border-b-2 -mb-px transition-colors flex items-center gap-1.5',
            activeTab === 'proposals'
              ? 'border-primary text-primary'
              : 'border-transparent text-muted-foreground hover:text-foreground'
          )}
        >
          <Inbox className="size-4" aria-hidden /> Vorschläge &amp; Eingang ({proposals.length})
        </button>
      </div>

      {activeTab === 'sources' && (
        <>
          {canCurate && <section aria-labelledby="kb-new" className="space-y-4 rounded-lg border border-border bg-card p-4">
            <h2 id="kb-new" className="text-sm font-semibold">Direkt zur Wissensbasis hinzufügen</h2>
            <form onSubmit={handleAddText} className="space-y-3">
              <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                <div className="sm:col-span-2 space-y-1">
                  <Label htmlFor="kb-title">Titel</Label>
                  <Input id="kb-title" value={title} onChange={(e) => setTitle(e.target.value)} maxLength={200} />
                </div>
                <div className="space-y-1">
                  <Label htmlFor="kb-kind">Art</Label>
                  <select disabled
                    id="kb-kind"
                    className="flex h-11 w-full rounded-md border border-input bg-transparent px-3 py-1 text-sm shadow-sm transition-colors focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring"
                    value="TEXT"
                  >
                    <option value="TEXT">Text</option>
                  </select>
                </div>
              </div>
              <div className="space-y-1">
                <Label htmlFor="kb-content">Inhalt</Label>
                <Textarea id="kb-content" rows={6} value={content} onChange={(e) => setContent(e.target.value)} />
              </div>
              <Button type="submit" disabled={saving || !title.trim() || !content.trim()}>
                Wissensquelle speichern
              </Button>
            </form>

            <form onSubmit={handleUpload} className="flex flex-wrap items-end gap-3 border-t border-border pt-4">
              <div className="space-y-1">
                <Label htmlFor="kb-file">Datei (.md oder .txt, max. 200 KB)</Label>
                <Input
                  id="kb-file"
                  type="file"
                  accept=".md,.txt"
                  onChange={(e) => setFile(e.target.files?.[0] ?? null)}
                />
              </div>
              <Button type="submit" variant="outline" disabled={saving || !file}>
                <Upload className="size-4" aria-hidden /> Hochladen
              </Button>
            </form>
          </section>}

          <section aria-labelledby="kb-list" className="space-y-2">
            <h2 id="kb-list" className="text-sm font-semibold">Aktive Quellen ({manualSources.length})</h2>
            {loading && <p className="text-sm text-muted-foreground">Lädt …</p>}
            {!loading && manualSources.length === 0 && (
              <p className="text-sm text-muted-foreground">
                Noch keine aktiven Quellen. Lege einen Text an, lade eine Datei hoch oder nimm Vorschläge an.
              </p>
            )}
            <ul className="divide-y divide-border rounded-lg border border-border bg-card">
              {manualSources.map((s) => (
                <li key={s.id} className="flex items-center gap-3 px-4 py-3">
                  <FileText className="size-4 text-muted-foreground" aria-hidden />
                  <div className="flex-1 min-w-0">
                    <div className="flex items-center gap-2">
                      <span className="text-sm font-medium truncate">{s.title}</span>
                      <Badge variant="secondary">Angenommen</Badge>
                      <Badge variant="outline" className={cn('text-xs uppercase', kindBadgeClass(s.kind))}>
                        {s.kind}
                      </Badge>
                    </div>
                    <div className="text-xs text-muted-foreground">
                      {s.kind === 'FILE' ? s.fileName : 'Text'} · {s.sizeChars} Zeichen · von {s.createdBy}
                    </div>
                    <KnowledgeContent projectId={projectId} id={s.id} />
                  </div>
                  {canCurate && <Button variant="ghost" size="icon" aria-label={`Löschen: ${s.title}`} onClick={() => handleDelete(s.id)}>
                    <Trash2 className="size-4" aria-hidden />
                  </Button>}
                </li>
              ))}
            </ul>
          </section>
        </>
      )}

      {activeTab === 'specs' && (
        <section aria-labelledby="kb-specs-heading" className="space-y-4">
          <div>
            <h2 id="kb-specs-heading" className="text-sm font-semibold">Freigegebene Spezifikationen ({releasedSpecs.length})</h2>
            <p className="text-xs text-muted-foreground">
              Rückfluss aus freigegebenen Releases. Diese Specs fließen automatisch als fachliche Referenz in KI-Aktivitäten ein.
            </p>
          </div>

          {loading && <p className="text-sm text-muted-foreground">Lädt freigegebene Specs …</p>}
          {!loading && releasedSpecs.length === 0 && (
            <div className="rounded-lg border border-border bg-card p-6 text-center">
              <Rocket className="size-8 mx-auto text-muted-foreground/60 mb-2" aria-hidden />
              <p className="text-sm font-medium">Noch keine freigegebenen Specs vorhanden</p>
              <p className="text-xs text-muted-foreground mt-1">
                Sobald ein Release mit Spezifikationen freigegeben wird, erscheinen die Versionen hier als Wissensquellen.
              </p>
            </div>
          )}

          <ul className="space-y-3">
            {releasedSpecs.map((s) => {
              const isExpanded = expandedSpecId === s.id;
              const previewContent = specPreviews[s.id];
              return (
                <li key={s.id} className="rounded-lg border border-border bg-card overflow-hidden">
                  <div className="p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                    <div className="space-y-1">
                      <div className="flex items-center gap-2">
                        <Badge variant="outline" className="bg-primary/10 text-primary border-primary/20 text-xs font-semibold">
                          SPEC
                        </Badge>
                        <h3 className="text-sm font-medium">{s.title}</h3>
                      </div>
                      <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-muted-foreground">
                        {s.mergeRequest && (
                          <span className="flex items-center gap-1 font-mono">
                            <GitPullRequest className="size-3 text-emerald-600 dark:text-emerald-400" aria-hidden />
                            {s.mergeRequest}
                          </span>
                        )}
                        {s.commitSha && (
                          <span className="flex items-center gap-1 font-mono">
                            <GitCommit className="size-3 text-muted-foreground" aria-hidden />
                            {s.commitSha.substring(0, 8)}
                          </span>
                        )}
                        <span>Freigegeben am {new Date(s.createdAt).toLocaleDateString('de-DE')}</span>
                      </div>
                    </div>
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => toggleSpecPreview(s.id)}
                      className="self-start sm:self-auto gap-1 text-xs"
                    >
                      {isExpanded ? (
                        <>
                          <ChevronUp className="size-3.5" aria-hidden /> Zuklappen
                        </>
                      ) : (
                        <>
                          <ChevronDown className="size-3.5" aria-hidden /> Version ansehen
                        </>
                      )}
                    </Button>
                  </div>

                  {isExpanded && (
                    <div className="border-t border-border bg-muted/30 p-4">
                      {loadingPreview && !previewContent ? (
                        <p className="text-xs text-muted-foreground">Lade Spec-Inhalt …</p>
                      ) : (
                        <div className="prose prose-sm dark:prose-invert max-w-none max-h-96 overflow-y-auto text-xs">
                          <ReactMarkdown>{previewContent || '*Kein Inhalt vorhanden*'}</ReactMarkdown>
                        </div>
                      )}
                    </div>
                  )}
                </li>
              );
            })}
          </ul>
        </section>
      )}

      {activeTab === 'proposals' && (
        <div className="space-y-6">
          <section aria-labelledby="kb-prop-new" className="space-y-4 rounded-lg border border-border bg-card p-4">
            <h2 id="kb-prop-new" className="text-sm font-semibold flex items-center gap-2">
              <PlusCircle className="size-4 text-primary" aria-hidden /> Neuen Vorschlag einreichen
            </h2>
            <p className="text-xs text-muted-foreground">
              Alle Projektmitglieder (inkl. Devs) können Standards, Entscheidungen und Glossarbegriffe vorschlagen.
              Kuratoren (PO, BA, RE, Admins) bzw. Devs für Standards/Entscheidungen prüfen und nehmen diese an.
            </p>
            <form onSubmit={handleCreateProposal} className="space-y-3">
              <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                <div className="sm:col-span-2 space-y-1">
                  <Label htmlFor="prop-title">Titel des Vorschlags</Label>
                  <Input id="prop-title" value={propTitle} onChange={(e) => setPropTitle(e.target.value)} maxLength={200} />
                </div>
                <div className="space-y-1">
                  <Label htmlFor="prop-kind">Art</Label>
                  <select
                    id="prop-kind"
                    className="flex h-11 w-full rounded-md border border-input bg-transparent px-3 py-1 text-sm shadow-sm transition-colors focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring"
                    value={propKind}
                    onChange={(e) => setPropKind(e.target.value as KnowledgeKind)}
                  >
                    <option value="STANDARD">Standard (Devs &amp; Kuratoren)</option>
                    <option value="DECISION">Entscheidung (Devs &amp; Kuratoren)</option>
                    <option value="GLOSSARY">Glossar (Kuratoren)</option>
                    <option value="REPO_DOC">Repo-Doku (Kuratoren)</option>
                    <option value="TEXT">Text (Kuratoren)</option>
                  </select>
                </div>
              </div>
              <div className="space-y-1">
                <Label htmlFor="prop-content">Inhalt / Begründung</Label>
                <Textarea id="prop-content" rows={4} value={propContent} onChange={(e) => setPropContent(e.target.value)} />
              </div>
              <Button type="submit" disabled={savingProp || !propTitle.trim() || !propContent.trim()}>
                Vorschlag einreichen
              </Button>
            </form>
          </section>

          <section aria-labelledby="kb-prop-list" className="space-y-2">
            <h2 id="kb-prop-list" className="text-sm font-semibold">Offene Vorschläge ({proposals.length})</h2>
            {loading && <p className="text-sm text-muted-foreground">Lädt Vorschläge …</p>}
            {!loading && proposals.length === 0 && (
              <div className="rounded-lg border border-border bg-card p-6 text-center">
                <Inbox className="size-8 mx-auto text-muted-foreground/60 mb-2" aria-hidden />
                <p className="text-sm font-medium">Keine offenen Vorschläge</p>
                <p className="text-xs text-muted-foreground mt-1">
                  Alle Vorschläge wurden bereits angenommen oder abgelehnt.
                </p>
              </div>
            )}
            <ul className="divide-y divide-border rounded-lg border border-border bg-card">
              {proposals.map((p) => (
                <li key={p.id} className="p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                  <div className="space-y-1 flex-1">
                    <div className="flex items-center gap-2">
                      <Badge variant="outline" className={cn('text-xs uppercase', kindBadgeClass(p.kind))}>
                        {p.kind}
                      </Badge>
                      <span className="text-sm font-medium">{p.title}</span>
                    </div>
                    <p className="text-xs text-muted-foreground line-clamp-2">
                      Eingereicht von <span className="font-medium text-foreground">{p.createdBy}</span> am{' '}
                      {new Date(p.createdAt).toLocaleDateString('de-DE')}
                    </p>
                    <Badge variant="outline">Vorschlag · noch kein KI-Kontext</Badge>
                    {p.originWorkItemId && <p className="break-all text-xs text-muted-foreground">Herkunft: Work Item {p.originWorkItemId}</p>}
                    {p.originSpecVersionId && <p className="break-all text-xs text-muted-foreground">Spec-Version: {p.originSpecVersionId}</p>}
                    {p.originRetroId && p.originWorkItemKey && (
                      <p className="text-xs text-muted-foreground">Aus Retro zu {p.originWorkItemKey}</p>
                    )}
                    <KnowledgeContent projectId={projectId} id={p.id} content={p.content} />
                    {canReview(p.kind) && p.content !== undefined && <details className="text-sm">
                      <summary className="cursor-pointer text-primary">Vor Annahme bearbeiten</summary>
                      <div className="mt-2 space-y-2">
                        <Label htmlFor={`proposal-title-${p.id}`}>Titel</Label>
                        <Input id={`proposal-title-${p.id}`} disabled={reviewing} value={proposalEdits[p.id]?.title ?? p.title}
                          onChange={(event) => setProposalEdits((prev) => ({ ...prev, [p.id]: { title: event.target.value, content: prev[p.id]?.content ?? p.content! } }))} />
                        <Label htmlFor={`proposal-content-${p.id}`}>Inhalt</Label>
                        <Textarea id={`proposal-content-${p.id}`} disabled={reviewing} value={proposalEdits[p.id]?.content ?? p.content}
                          onChange={(event) => setProposalEdits((prev) => ({ ...prev, [p.id]: { title: prev[p.id]?.title ?? p.title, content: event.target.value } }))} />
                      </div>
                    </details>}
                  </div>
                  {canReview(p.kind) && <div className="flex items-center gap-2 self-end sm:self-center">
                    <Button
                      size="sm"
                      variant="default"
                      className="gap-1 text-xs"
                      disabled={reviewing || (proposalEdits[p.id] && (!proposalEdits[p.id].title.trim() || !proposalEdits[p.id].content.trim()))}
                      onClick={() => handleAcceptProposal(p.id, proposalEdits[p.id])}
                    >
                      <Check className="size-3.5" aria-hidden /> Annehmen
                    </Button>
                    <Button
                      size="sm"
                      variant="outline"
                      className="gap-1 text-xs text-destructive hover:bg-destructive/10"
                      onClick={() => handleRejectProposal(p.id)}
                      disabled={reviewing}
                    >
                      <X className="size-3.5" aria-hidden /> Ablehnen
                    </Button>
                  </div>}
                </li>
              ))}
            </ul>
          </section>
        </div>
      )}
    </div>
  );
}

function KnowledgeContent({ projectId, id, content }: { projectId: string; id: string; content?: string }) {
  const [open, setOpen] = useState(false);
  const detail = useQuery({ queryKey: ['knowledge-detail', projectId, id], enabled: open && content === undefined,
    queryFn: () => getKnowledge(projectId, id),
  });
  return <div className="mt-2 space-y-2">
    <Button size="sm" variant="outline" aria-expanded={open} onClick={() => setOpen(!open)}>{open ? 'Inhalt schließen' : 'Inhalt prüfen'}</Button>
    {open && <div className="prose prose-sm max-h-96 max-w-none overflow-auto rounded bg-muted p-3 text-sm">
      {detail.isFetching ? <p role="status">Inhalt wird geladen …</p> : detail.error ? <ErrorNote error={detail.error} onRetry={() => detail.refetch()} />
        : <ReactMarkdown>{content ?? detail.data?.content ?? ''}</ReactMarkdown>}
    </div>}
  </div>;
}
