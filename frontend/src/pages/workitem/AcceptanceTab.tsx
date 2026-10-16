import { toast } from 'sonner';
import { CheckCircle2, RotateCcw } from 'lucide-react';
import { useAcceptances, useRecordAcceptance, useRequestRetest, useSpec } from '@/api/hooks';
import type { ApiError } from '@/api/problem';
import { usePersona } from '@/app/PersonaProvider';
import { AcceptanceCard } from '@/features/acceptance/AcceptanceCard';
import { Button } from '@/components/ui/button';
import { EmptyState } from '@/shared/EmptyState';
import { useItemContext } from './WorkItemLayout';

export default function AcceptanceTab() {
  const { item } = useItemContext();
  const { persona } = usePersona();
  const { data: spec, isLoading } = useSpec(item.key ?? '');
  const specId = spec?.id ?? '';
  const { data: acceptances = [] } = useAcceptances(spec?.id);
  const recordAcceptance = useRecordAcceptance(specId);
  const requestRetest = useRequestRetest(specId);

  if (isLoading) return <p role="status">Abnahmen werden geladen …</p>;
  if (!spec) {
    return (
      <EmptyState
        title="Noch keine Spec"
        text="Erzeuge zuerst eine Spec, bevor eine Abnahme durchgeführt werden kann."
      />
    );
  }

  const stageStr = String(item.stage ?? '');

  async function onAccept(role: string) {
    try {
      await recordAcceptance.mutateAsync({ role, comment: 'Abnahme erfolgreich' });
      toast.success(`Abnahme (${role}) gespeichert.`);
    } catch (e) {
      toast.error((e as ApiError).message);
    }
  }

  async function onRetest(role: string) {
    try {
      await requestRetest.mutateAsync({ role, reason: 'Retest angefordert' });
      toast.success('Retest angefordert – zurück auf Dev-Test.');
    } catch (e) {
      toast.error((e as ApiError).message);
    }
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-lg font-semibold">Abnahme (Gate 2) · v{spec.versionNo}</h2>
        <div className="flex flex-wrap gap-2">
          <Button
            onClick={() => onAccept(persona?.role === 'QA' || persona?.role === 'RE' ? persona.role : 'QA')}
            disabled={recordAcceptance.isPending}
          >
            <CheckCircle2 className="mr-1.5 size-4" aria-hidden />
            Abnehmen
          </Button>
          <Button
            variant="outline"
            onClick={() => onRetest(persona?.role === 'QA' || persona?.role === 'RE' ? persona.role : 'QA')}
            disabled={requestRetest.isPending}
          >
            <RotateCcw className="mr-1.5 size-4" aria-hidden />
            Retest anfordern
          </Button>
        </div>
      </div>

      {acceptances.length === 0 ? (
        <AcceptanceCard
          acceptance={{
            id: `pending-${specId}`,
            specVersionId: specId,
            personaId: persona?.name ?? 'QA / RE',
            role: persona?.role ?? 'QA',
            status: stageStr === 'ACCEPTED' || stageStr === 'PRODUCTION' ? 'ACCEPTED' : 'PENDING',
            comment: 'Bereit zur Abnahme auf Staging.',
          }}
        />
      ) : (
        <div className="grid gap-3 md:grid-cols-2">
          {acceptances.map((a) => (
            <AcceptanceCard
              key={a.id}
              acceptance={{
                id: a.id,
                specVersionId: a.specVersionId,
                personaId: a.persona.name,
                role: a.role,
                status: a.status,
                acceptedAt: a.acceptedAt,
                retestReason: a.retestReason,
                comment: a.comment,
              }}
            />
          ))}
        </div>
      )}
    </div>
  );
}
