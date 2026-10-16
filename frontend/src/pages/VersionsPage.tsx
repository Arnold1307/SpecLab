import { useState } from 'react';
import { Link } from 'react-router';
import { toast } from 'sonner';
import { Archive, History, Play, Rocket } from 'lucide-react';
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
import { ReleaseCard } from '@/features/release/ReleaseCard';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';

export default function VersionsPage() {
  const { data: board } = useBoard('ALL');
  const allCards =
    board?.columns.flatMap((col) => col.cards.map((c) => ({ ...c, stage: col.stage }))) ?? [];
  const [selectedKey, setSelectedKey] = useState<string>('PROJ-347');
  const activeCard = allCards.find((c) => c.key === selectedKey) ?? allCards[0];
  const activeKey = activeCard?.key ?? 'PROJ-347';

  const { data: workItem } = useWorkItem(activeKey);
  const { data: spec } = useSpec(activeKey);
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
        <Link to={`/items/${activeKey}/spec`} className="text-sm text-primary underline">
          Zum Feature {activeKey} →
        </Link>
      </div>

      {spec && (
        <div className="grid gap-6 md:grid-cols-2">
          <Card>
            <CardHeader className="pb-2">
              <CardTitle className="flex items-center gap-2 text-lg">
                <Rocket className="size-5 text-primary" aria-hidden />
                Release &amp; Demo-Simulation
              </CardTitle>
            </CardHeader>
            <CardContent className="space-y-4">
              <ReleaseCard
                release={{
                  id: specId.slice(0, 8),
                  workItemId,
                  specVersionId: specId,
                  status: activeCard?.stage ?? spec.status ?? 'DRAFT',
                }}
                onTransition={(target) => {
                  if (target === 'STAGING') onStartDemo();
                  if (target === 'PRODUCTION') onReleaseProd();
                }}
              />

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

              {demoPhases.length > 0 && (
                <ul className="space-y-2 border-t border-border pt-3 text-sm">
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
      )}
    </div>
  );
}
