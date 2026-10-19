import { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { toast } from 'sonner';
import { Archive, History, Play, Rocket, BookOpen, GitPullRequest, GitCommit } from 'lucide-react';
import {
  useArchiveSpec,
  useBoard,
  useChangelog,
  useReleaseDemoStatus,
  useReleaseToProd,
  useSpec,
  useStartDemoSimulation,
  useWorkItem,
} from '@/api/hooks';
import type { ApiError } from '@/api/problem';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';
import { Badge } from '@/components/ui/badge';
import { EmptyState } from '@/shared/EmptyState';
import { useProjectOptional } from '@/app/ProjectProvider';
import { listReleasedSpecs, type ReleasedSpecView } from '@/api/knowledgeApi';

export default function VersionsPage() {
  const projectCtx = useProjectOptional();
  const activeProject = projectCtx?.activeProject ?? null;
  const [projectSpecs, setProjectSpecs] = useState<ReleasedSpecView[]>([]);

  useEffect(() => {
    if (activeProject?.id) {
      listReleasedSpecs(activeProject.id)
        .then(setProjectSpecs)
        .catch(() => setProjectSpecs([]));
    }
  }, [activeProject?.id]);

  const { data: board, isLoading: isBoardLoading, isError: isBoardError, error: boardError } = useBoard('ALL');
  const allCards =
    board?.columns.flatMap((col) => col.cards.map((c) => ({ ...c, stage: col.stage }))) ?? [];
  const [selectedKey, setSelectedKey] = useState<string>('');
  const activeKey = selectedKey || allCards[0]?.key || '';

  const { data: workItem } = useWorkItem(activeKey);
  const { data: spec, isLoading: isSpecLoading } = useSpec(activeKey);
  const workItemId = workItem?.id ?? '';
  const specId = spec?.id ?? '';

  const { data: changelog = [] } = useChangelog(spec?.id);
  const { data: demoPhases = [] } = useReleaseDemoStatus(workItem?.id);
  const startDemo = useStartDemoSimulation(workItemId);
  const releaseToProd = useReleaseToProd(workItemId);
  const archiveSpec = useArchiveSpec(specId);
  const [summary, setSummary] = useState('');

  async function onStartDemo() {
    try {
      await startDemo.mutateAsync();
      toast.success('Demo-Simulation gestartet.');
    } catch (e) {
      toast.error((e as ApiError).message);
    }
  }

  async function onReleaseProd() {
    try {
      await releaseToProd.mutateAsync();
      toast.success('Feature erfolgreich nach Production freigegeben.');
    } catch (e) {
      toast.error((e as ApiError).message);
    }
  }

  async function onArchive() {
    try {
      await archiveSpec.mutateAsync(summary.trim() || 'Archiviert nach Live-Gang');
      setSummary('');
      toast.success('Spec-Version archiviert und im Changelog vermerkt.');
    } catch (e) {
      toast.error((e as ApiError).message);
    }
  }

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      <header className="space-y-1">
        <h1 className="text-2xl font-semibold">Versionen, Releases &amp; Archiv</h1>
        <p className="text-sm text-muted-foreground">
          Übersicht über Spec-Versionen, Demo-Phasen, Production-Releases und den lückenlosen Änderungsverlauf.
        </p>
      </header>

      {isBoardError && (
        <div role="alert" className="rounded-xl border border-destructive/30 bg-destructive/10 p-4 text-sm text-destructive">
          Fehler beim Laden des Boards: {(boardError as ApiError)?.message ?? 'Unbekannter Fehler'}
        </div>
      )}

      {isBoardLoading ? (
        <p role="status" className="text-sm text-muted-foreground">Lade Features …</p>
      ) : allCards.length === 0 ? (
        <EmptyState
          title="Keine Features"
          text="Keine Features auf dem Board gefunden."
        />
      ) : (
        <>
          <div className="flex flex-wrap items-center gap-3">
            <Label htmlFor="version-feature-select" className="text-sm font-medium">
              Feature auswählen
            </Label>
            <Select
              value={activeKey}
              onValueChange={(val: string | null) => {
                if (val) setSelectedKey(val);
              }}
            >
              <SelectTrigger id="version-feature-select" className="w-80">
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                {allCards.map((c) => (
                  <SelectItem key={c.key} value={c.key}>
                    {c.key} · {c.title} ({c.stage})
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
            {activeKey && (
              <Link to={`/items/${activeKey}/spec`} className="text-sm text-primary underline">
                Zum Feature {activeKey} →
              </Link>
            )}
          </div>

          {isSpecLoading ? (
            <p role="status" className="text-sm text-muted-foreground">Lade Spec-Daten …</p>
          ) : spec ? (
            <div className="grid gap-6 md:grid-cols-2">
              <Card>
                <CardHeader className="pb-2">
                  <CardTitle className="flex items-center gap-2 text-lg">
                    <Rocket className="size-5 text-primary" aria-hidden />
                    Release &amp; Demo-Simulation
                  </CardTitle>
                </CardHeader>
                <CardContent className="space-y-4">
                  <div className="flex flex-wrap gap-2">
                    <Button size="sm" variant="outline" onClick={onStartDemo} disabled={startDemo.isPending}>
                      <Play className="mr-1.5 size-4" aria-hidden />
                      Demo-Simulation starten
                    </Button>
                    <Button size="sm" onClick={onReleaseProd} disabled={releaseToProd.isPending}>
                      <Rocket className="mr-1.5 size-4" aria-hidden />
                      Nach Production freigeben
                    </Button>
                  </div>

                  <div className="border-t border-border pt-3">
                    <h3 className="mb-2 text-sm font-semibold">Demo-Simulation Phasen</h3>
                    {demoPhases.length === 0 ? (
                      <EmptyState
                        title="Keine Simulationsphasen"
                        text="Noch keine Demo-Simulation für dieses Feature gestartet."
                      />
                    ) : (
                      <ul className="space-y-2 text-sm">
                        {demoPhases.map((p) => (
                          <li key={p.id} className="rounded bg-muted p-2">
                            <div className="flex items-center justify-between font-medium">
                              <span>{p.phaseLabel}</span>
                              <span className="text-xs text-muted-foreground">
                                {p.completed ? 'Abgeschlossen' : 'Läuft …'}
                              </span>
                            </div>
                            {p.simulatorNotes && (
                              <p className="mt-1 text-xs text-muted-foreground">{p.simulatorNotes}</p>
                            )}
                          </li>
                        ))}
                      </ul>
                    )}
                  </div>
                </CardContent>
              </Card>

              <Card>
                <CardHeader className="pb-2">
                  <CardTitle className="flex items-center gap-2 text-lg">
                    <History className="size-5 text-primary" aria-hidden />
                    Archiv &amp; Changelog (v{spec.versionNo})
                  </CardTitle>
                </CardHeader>
                <CardContent className="space-y-4">
                  <div className="space-y-2">
                    <Label htmlFor="archive-summary">Version archivieren</Label>
                    <div className="flex gap-2">
                      <Input
                        id="archive-summary"
                        value={summary}
                        onChange={(e) => setSummary(e.target.value)}
                        placeholder="Zusammenfassung für das Archiv …"
                      />
                      <Button variant="outline" onClick={onArchive} disabled={archiveSpec.isPending}>
                        <Archive className="mr-1.5 size-4" aria-hidden />
                        Archivieren
                      </Button>
                    </div>
                  </div>

                  {changelog.length === 0 ? (
                    <p className="text-sm text-muted-foreground">Noch keine Changelog-Einträge für diese Version.</p>
                  ) : (
                    <ol className="space-y-3 border-t border-border pt-3 text-sm">
                      {changelog.map((entry) => (
                        <li key={entry.id} className="border-l-2 border-primary pl-3">
                          <div className="flex items-center justify-between text-xs text-muted-foreground">
                            <span>{entry.entryTypeLabel}</span>
                            <time>{new Date(entry.changedAt).toLocaleString('de-DE')}</time>
                          </div>
                          <p className="font-medium">{entry.title}</p>
                          {entry.description && <p className="text-muted-foreground">{entry.description}</p>}
                        </li>
                      ))}
                    </ol>
                  )}
                </CardContent>
              </Card>
            </div>
          ) : (
            <EmptyState
              title="Keine Spec vorhanden"
              text={`Für Feature ${activeKey} wurde noch keine Spec erstellt.`}
            />
          )}

          {/* Projekt-Freigaben & gemergte Specs (Rückfluss) */}
          <section aria-labelledby="versions-specs-title" className="space-y-3 pt-6 border-t border-border">
            <div className="flex items-center justify-between">
              <div>
                <h2 id="versions-specs-title" className="flex items-center gap-2 text-lg font-semibold">
                  <BookOpen className="size-5 text-primary" aria-hidden />
                  Freigegebene Specs im Projekt ({projectSpecs.length})
                </h2>
                <p className="text-xs text-muted-foreground">
                  Specs fließen nach Freigabe und Merge automatisch in die Wissensbasis zurück.
                </p>
              </div>
              <Link to="/wissen" className="text-xs text-primary underline">
                Zur Wissensbasis →
              </Link>
            </div>

            {projectSpecs.length === 0 ? (
              <p className="text-sm text-muted-foreground">
                Noch keine freigegebenen Specs für dieses Projekt vorhanden.
              </p>
            ) : (
              <div className="grid gap-3 sm:grid-cols-2">
                {projectSpecs.map((s) => (
                  <Card key={s.id} className="p-3 space-y-2">
                    <div className="flex items-start justify-between gap-2">
                      <span className="text-sm font-medium">{s.title}</span>
                      {s.releaseId ? (
                        <Badge variant="default" className="text-xs">
                          <Rocket className="mr-1 size-3" aria-hidden /> Veröffentlicht
                        </Badge>
                      ) : (
                        <Badge variant="outline" className="text-xs text-muted-foreground">
                          Gemergt
                        </Badge>
                      )}
                    </div>
                    <div className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
                      {s.mergeRequest && (
                        <span className="flex items-center gap-1 font-mono">
                          <GitPullRequest className="size-3 text-primary" aria-hidden />
                          {s.mergeRequest}
                        </span>
                      )}
                      {s.commitSha && (
                        <span className="flex items-center gap-1 font-mono">
                          <GitCommit className="size-3 text-muted-foreground" aria-hidden />
                          {s.commitSha.length > 7 ? s.commitSha.substring(0, 7) : s.commitSha}
                        </span>
                      )}
                      <span>· {new Date(s.createdAt).toLocaleDateString('de-DE')}</span>
                    </div>
                  </Card>
                ))}
              </div>
            )}
          </section>
        </>
      )}
    </div>
  );
}
