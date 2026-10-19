import { useEffect, useState, type FormEvent } from 'react';
import { BookOpen, FileText, Trash2, Upload, GitPullRequest, GitCommit, Rocket, ChevronDown, ChevronUp } from 'lucide-react';
import ReactMarkdown from 'react-markdown';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert';
import { Badge } from '@/components/ui/badge';
import { useProject } from '@/app/ProjectProvider';
import {
  listKnowledge,
  listReleasedSpecs,
  getKnowledge,
  addKnowledgeText,
  uploadKnowledgeFile,
  deleteKnowledge,
  type KnowledgeView,
  type ReleasedSpecView,
} from '@/api/knowledgeApi';
import { cn } from '@/lib/utils';

export default function KnowledgePage() {
  const { activeProject } = useProject();
  const projectId = activeProject?.id ?? null;

  const [activeTab, setActiveTab] = useState<'sources' | 'specs'>('sources');
  const [sources, setSources] = useState<KnowledgeView[]>([]);
  const [releasedSpecs, setReleasedSpecs] = useState<ReleasedSpecView[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [title, setTitle] = useState('');
  const [content, setContent] = useState('');
  const [file, setFile] = useState<File | null>(null);
  const [saving, setSaving] = useState(false);

  // Cache for spec markdown previews by spec source ID
  const [expandedSpecId, setExpandedSpecId] = useState<string | null>(null);
  const [specPreviews, setSpecPreviews] = useState<Record<string, string>>({});
  const [loadingPreview, setLoadingPreview] = useState(false);

  async function load(id: string) {
    setLoading(true);
    setError(null);
    try {
      const [kList, sList] = await Promise.all([
        listKnowledge(id),
        listReleasedSpecs(id).catch(() => [] as ReleasedSpecView[]),
      ]);
      setSources(kList);
      setReleasedSpecs(sList);
    } catch (err: any) {
      setError(err?.detail || 'Wissensquellen konnten nicht geladen werden.');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    if (projectId) {
      setSources([]);
      setReleasedSpecs([]);
      setExpandedSpecId(null);
      load(projectId);
    }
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
    } catch (err: any) {
      setError(err?.detail || 'Die Quelle konnte nicht gespeichert werden.');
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
    } catch (err: any) {
      setError(err?.detail || 'Die Datei konnte nicht hochgeladen werden.');
    } finally {
      setSaving(false);
    }
  }

  async function handleDelete(id: string) {
    if (!projectId) return;
    setError(null);
    try {
      await deleteKnowledge(projectId, id);
      await load(projectId);
    } catch (err: any) {
      setError(err?.detail || 'Die Quelle konnte nicht gelöscht werden.');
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
      } catch (err: any) {
        setError(err?.detail || 'Vorschau der Spec konnte nicht geladen werden.');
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
  const manualSources = sources.filter((s) => s.kind !== 'SPEC');

  return (
    <div className="mx-auto max-w-3xl space-y-6 p-6">
      <header className="space-y-1">
        <h1 className="flex items-center gap-2 text-xl font-semibold">
          <BookOpen className="size-5" aria-hidden /> Wissensbasis
        </h1>
        <p className="text-sm text-muted-foreground">
          Texte, Dokumente und freigegebene Specs zu {activeProject?.name}. Die KI nutzt sie bei der Spec-Erstellung und bei Werkstatt-Fragen.
        </p>
      </header>

      {error && (
        <Alert variant="destructive">
          <AlertTitle>Fehler</AlertTitle>
          <AlertDescription>{error}</AlertDescription>
        </Alert>
      )}

      {/* Tabs zur Navigation zwischen manuellen Quellen und freigegebenen Specs */}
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
      </div>

      {activeTab === 'sources' && (
        <>
          <section aria-labelledby="kb-new" className="space-y-4 rounded-lg border border-border bg-card p-4">
            <h2 id="kb-new" className="text-sm font-semibold">Text hinzufügen</h2>
            <form onSubmit={handleAddText} className="space-y-3">
              <div className="space-y-1">
                <Label htmlFor="kb-title">Titel</Label>
                <Input id="kb-title" value={title} onChange={(e) => setTitle(e.target.value)} maxLength={200} />
              </div>
              <div className="space-y-1">
                <Label htmlFor="kb-content">Inhalt</Label>
                <Textarea id="kb-content" rows={6} value={content} onChange={(e) => setContent(e.target.value)} />
              </div>
              <Button type="submit" disabled={saving || !title.trim() || !content.trim()}>
                Text speichern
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
          </section>

          <section aria-labelledby="kb-list" className="space-y-2">
            <h2 id="kb-list" className="text-sm font-semibold">Quellen</h2>
            {loading && <p className="text-sm text-muted-foreground">Lädt …</p>}
            {!loading && manualSources.length === 0 && (
              <p className="text-sm text-muted-foreground">
                Noch keine Quellen. Lege einen Text an oder lade eine Datei hoch.
              </p>
            )}
            <ul className="divide-y divide-border rounded-lg border border-border bg-card">
              {manualSources.map((s) => (
                <li key={s.id} className="flex items-center gap-3 px-4 py-3">
                  <FileText className="size-4 text-muted-foreground" aria-hidden />
                  <div className="flex-1">
                    <div className="text-sm font-medium">{s.title}</div>
                    <div className="text-xs text-muted-foreground">
                      {s.kind === 'FILE' ? s.fileName : 'Text'} · {s.sizeChars} Zeichen
                    </div>
                  </div>
                  <Button variant="ghost" size="icon" aria-label={`Löschen: ${s.title}`} onClick={() => handleDelete(s.id)}>
                    <Trash2 className="size-4" aria-hidden />
                  </Button>
                </li>
              ))}
            </ul>
          </section>
        </>
      )}

      {activeTab === 'specs' && (
        <section aria-labelledby="specs-list" className="space-y-3">
          <div>
            <h2 id="specs-list" className="text-sm font-semibold">Freigegebene Specs &amp; Rückfluss</h2>
            <p className="text-xs text-muted-foreground">
              Releases und Merges fließen automatisch als Spec in die Wissensbasis ein und dienen als unveränderlicher Kontext.
            </p>
          </div>

          {loading && <p className="text-sm text-muted-foreground">Lädt …</p>}

          {!loading && releasedSpecs.length === 0 && (
            <div className="rounded-lg border border-dashed border-border p-6 text-center text-sm text-muted-foreground">
              Noch keine freigegebenen Specs. Freigegebene Specs fließen nach dem Release automatisch hier ein.
            </div>
          )}

          <ul className="space-y-3">
            {releasedSpecs.map((spec) => {
              const isExpanded = expandedSpecId === spec.id;
              return (
                <li key={spec.id} className="rounded-lg border border-border bg-card p-4 space-y-3">
                  <div className="flex flex-wrap items-start justify-between gap-2">
                    <div className="space-y-1">
                      <div className="flex items-center gap-2">
                        <span className="text-sm font-medium">{spec.title}</span>
                        {spec.releaseId ? (
                          <Badge variant="default" className="text-xs">
                            <Rocket className="mr-1 size-3" aria-hidden /> Veröffentlicht
                          </Badge>
                        ) : (
                          <Badge variant="outline" className="text-xs text-muted-foreground">
                            Gemergt, noch keinem Release zugeordnet
                          </Badge>
                        )}
                      </div>
                      <div className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
                        {spec.mergeRequest && (
                          <span className="flex items-center gap-1 font-mono">
                            <GitPullRequest className="size-3 text-primary" aria-hidden />
                            {spec.mergeRequest}
                          </span>
                        )}
                        {spec.commitSha && (
                          <span className="flex items-center gap-1 font-mono">
                            <GitCommit className="size-3 text-muted-foreground" aria-hidden />
                            {spec.commitSha.length > 7 ? spec.commitSha.substring(0, 7) : spec.commitSha}
                          </span>
                        )}
                        <span>· {new Date(spec.createdAt).toLocaleString('de-DE')}</span>
                      </div>
                    </div>

                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => toggleSpecPreview(spec.id)}
                      className="text-xs"
                    >
                      {isExpanded ? (
                        <>
                          <ChevronUp className="mr-1 size-3" aria-hidden /> Schließen
                        </>
                      ) : (
                        <>
                          <ChevronDown className="mr-1 size-3" aria-hidden /> Spec anzeigen
                        </>
                      )}
                    </Button>
                  </div>

                  {isExpanded && (
                    <div className="border-t border-border pt-3 mt-2">
                      {loadingPreview && !specPreviews[spec.id] ? (
                        <p className="text-xs text-muted-foreground">Lade Spec-Inhalt …</p>
                      ) : (
                        <div className="rounded border border-border/60 bg-muted/30 p-3 text-xs">
                          <ReactMarkdown>{specPreviews[spec.id] ?? ''}</ReactMarkdown>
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
    </div>
  );
}
