import { toast } from 'sonner';
import { Play, Rocket } from 'lucide-react';
import { useReleaseDemoStatus, useReleaseToProd, useSpec, useStartDemoSimulation } from '@/api/hooks';
import type { ApiError } from '@/api/problem';
import { ReleaseCard } from '@/features/release/ReleaseCard';
import { Button } from '@/components/ui/button';
import { EmptyState } from '@/shared/EmptyState';
import { useItemContext } from './WorkItemLayout';

export default function ReleaseTab() {
  const { item } = useItemContext();
  const itemId = item.id ?? '';
  const { data: spec, isLoading } = useSpec(item.key ?? '');
  const { data: demoPhases = [] } = useReleaseDemoStatus(item.id);
  const startDemo = useStartDemoSimulation(itemId);
  const releaseToProd = useReleaseToProd(itemId);

  if (isLoading) return <p role="status">Release-Status wird geladen …</p>;
  if (!spec) {
    return (
      <EmptyState
        title="Noch keine Spec"
        text="Erzeuge zuerst eine Spec, bevor ein Release durchgeführt werden kann."
      />
    );
  }

  const specId = spec.id ?? '';

  async function handleTransition(target: string) {
    try {
      if (target === 'STAGING') {
        await startDemo.mutateAsync();
        toast.success('Demo-Simulation gestartet.');
      } else if (target === 'PRODUCTION') {
        await releaseToProd.mutateAsync();
        toast.success('Feature nach Production freigegeben.');
      }
    } catch (e) {
      toast.error((e as ApiError).message);
    }
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-lg font-semibold">Release &amp; Demo-Simulation</h2>
        <div className="flex flex-wrap gap-2">
          <Button
            size="sm"
            variant="outline"
            onClick={() => handleTransition('STAGING')}
            disabled={startDemo.isPending}
          >
            <Play className="mr-1.5 size-4" aria-hidden />
            Demo-Simulation starten
          </Button>
          <Button
            size="sm"
            onClick={() => handleTransition('PRODUCTION')}
            disabled={releaseToProd.isPending}
          >
            <Rocket className="mr-1.5 size-4" aria-hidden />
            Nach Production freigeben
          </Button>
        </div>
      </div>

      {demoPhases.length === 0 ? (
        <EmptyState
          title="Keine Simulation gestartet"
          text="Noch keine Demo-Simulation gestartet. Klicke auf &quot;Demo-Simulation starten&quot;, um den Ablauf zu simulieren."
        />
      ) : (
        <>
          <ReleaseCard
            release={{
              id: specId.slice(0, 8),
              workItemId: itemId,
              specVersionId: specId,
              status: String(item.stage ?? 'DRAFT'),
            }}
            onTransition={handleTransition}
          />

          <section aria-label="Demo-Phasen" className="space-y-2">
            <h3 className="text-sm font-semibold">Demo-Simulationsphasen</h3>
            <ul className="space-y-2 text-sm">
              {demoPhases.map((p) => (
                <li key={p.id} className="rounded-lg border border-border bg-card p-3">
                  <div className="flex items-center justify-between font-medium">
                    <span>{p.phaseLabel}</span>
                    <span className="text-xs text-muted-foreground">
                      {p.completed ? 'Abgeschlossen' : 'Aktiv'}
                    </span>
                  </div>
                  {p.simulatorNotes && (
                    <p className="mt-1 text-xs text-muted-foreground">{p.simulatorNotes}</p>
                  )}
                </li>
              ))}
            </ul>
          </section>
        </>
      )}
    </div>
  );
}
