import { useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { toast } from 'sonner';
import { Pencil, Plus, Trash2 } from 'lucide-react';
import {
  useQuality,
  useReview,
  useScenarioDelete,
  useScenarioSave,
  useSpec,
  useSpecFiles,
  useSpecVersion,
  useSubmitSpec,
  useTaskDelete,
  useTaskSave,
} from '@/api/hooks';
import { useEventStream } from '@/api/useEventStream';
import type { ApiError } from '@/api/problem';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';
import { EmptyState } from '@/shared/EmptyState';
import { ErrorNote } from '@/shared/ErrorNote';
import { QualityLight } from '@/shared/QualityLight';
import { DependencyEditor } from '@/features/spec/DependencyEditor';
import { SpecDocument } from '@/features/spec/SpecDocument';
import { ScenarioDialog, type ScenarioForm } from '@/features/spec/ScenarioDialog';
import { RepoFilesView } from '@/features/spec/RepoFilesView';
import { SubmitDialog } from '@/features/spec/SubmitDialog';
import { ModelSelector } from '@/features/ai/ModelSelector';
import { SpecHandoff } from '@/features/spec/SpecHandoff';
import { KnowledgeProposalAction } from '@/features/ai/KnowledgeProposalAction';
import { TicketBreakdown } from '@/features/spec/TicketBreakdown';
import { TicketPlanPanel } from '@/features/spec/TicketPlanPanel';
import { SpecQuestions } from '@/features/spec/SpecQuestions';
import { useItemContext } from './WorkItemLayout';

const STATUS: Record<string, string> = {
  DRAFT: 'Entwurf',
  IN_REVIEW: 'In Freigabe',
  APPROVED: 'Freigegeben',
  SUPERSEDED: 'Ersetzt',
  ARCHIVED: 'Archiviert',
};

export default function SpecTab() {
  const { item } = useItemContext();
  const navigate = useNavigate();
  const latest = useSpec(item.key);
  const [selected, setSelected] = useState<string | undefined>();
  const older = useSpecVersion(selected && selected !== latest.data?.id ? selected : undefined);
  const historical = !!selected && selected !== latest.data?.id;
  const spec = historical ? older.data : latest.data;
  const [showFiles, setShowFiles] = useState(false);
  const files = useSpecFiles(spec?.id, showFiles);
  const quality = useQuality(spec?.id);
  const review = useReview(latest.data && latest.data.versionNo > 1 ? latest.data.id : undefined);
  const saveScenario = useScenarioSave(spec?.id ?? '');
  const deleteScenario = useScenarioDelete(spec?.id ?? '');
  const saveTask = useTaskSave(spec?.id ?? '');
  const deleteTask = useTaskDelete(spec?.id ?? '');
  const submit = useSubmitSpec(spec?.id ?? '');
  const regenerate = useEventStream<unknown>();
  const [scenario, setScenario] = useState<ScenarioForm | null>(null);
  const [confirm, setConfirm] = useState(false);
  const [newTask, setNewTask] = useState('');

  if (latest.isLoading || (historical && older.isLoading)) return <p role="status">Spec wird geladen …</p>;
  if (latest.error && (latest.error as ApiError).status !== 404) return <ErrorNote error={latest.error as ApiError} />;
  if (historical && older.error) return <ErrorNote error={older.error as ApiError} />;
  if (!spec)
    return (
      <EmptyState
        title="Noch keine Spec"
        text="Beantworte in der Werkstatt ein paar Fragen und erzeuge dann in Schritt ③ die Spec."
      />
    );

  const isLatest = spec.id === latest.data?.id;
  const editable = isLatest && spec.status === 'DRAFT' && item.stage === 'DRAFT';
  const canToggleTasks = editable;
  const cleanForSubmit = quality.data?.overall === 'GREEN' && (spec.openPoints?.length ?? 0) === 0;

  async function doSubmit(confirmWarnings: boolean) {
    try {
      await submit.mutateAsync(confirmWarnings);
      toast.success('Eingereicht – RE und Dev werden um Freigabe gebeten.');
      navigate(`/items/${item.key}/freigabe`);
    } catch (e) {
      toast.error((e as ApiError).message);
    }
    setConfirm(false);
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center gap-3">
        <Label htmlFor="version" className="text-sm">
          Version
        </Label>
        <Select
          value={spec.id}
          onValueChange={(val: string | null) => {
            if (val) setSelected(val);
          }}
        >
          <SelectTrigger id="version" className="w-56">
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            {spec.versions?.map((v) => (
              <SelectItem key={v.id} value={v.id}>
                v{v.versionNo} · {STATUS[v.status] ?? v.status}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
        <span className="text-sm text-muted-foreground">
          {STATUS[spec.status] ?? spec.status}
          {spec.mergeRequestRef ? ` · Merge Request ${spec.mergeRequestRef}` : ''}
        </span>
        <Button
          variant="outline"
          size="sm"
          className="ml-auto"
          aria-pressed={showFiles}
          onClick={() => setShowFiles(!showFiles)}
        >
          {showFiles ? 'Als Dokument ansehen' : 'Exportdateien ansehen'}
        </Button>
      </div>

      {review.data?.previousChangeRequest && isLatest && spec.status === 'DRAFT' && (
        <p role="note" className="rounded-lg bg-open-bg p-3 text-sm text-open">
          {review.data.previousChangeRequest.personaName} hat Änderungen angefordert: „
          {review.data.previousChangeRequest.comment}“
        </p>
      )}
      {spec.outdated && editable && (
        <div role="note" className="flex items-center gap-3 rounded-lg bg-open-bg p-3 text-sm text-open">
          Nicht mehr aktuell – in der Werkstatt wurde eine Entscheidung geändert.
          <Button
            size="sm"
            variant="outline"
            disabled={regenerate.running}
            onClick={async () => {
              await regenerate.run(`/api/work-items/${item.key}/spec`);
              latest.refetch?.();
            }}
          >
            Neu erzeugen
          </Button>
          <span aria-live="polite">{regenerate.status}</span>
        </div>
      )}
      {editable && <ModelSelector purpose="SPEC_GENERATE" disabled={regenerate.running} />}
      <ErrorNote error={regenerate.error} />

      {quality.data && <QualityLight report={quality.data} />}
      {item.projectId && <Link className="inline-block text-sm text-primary underline" to={`/ask?projectId=${encodeURIComponent(item.projectId)}&specVersionId=${encodeURIComponent(spec.id!)}`}>/ask · Diese Spec-Version fragen</Link>}
      {(spec.status === 'APPROVED' || spec.status === 'ARCHIVED') && <SpecHandoff key={spec.id} specId={spec.id!} versionNo={spec.versionNo!} ticketKey={item.key} />}
      {spec.status === 'APPROVED' && <TicketBreakdown key={`tickets-${spec.id}`} specId={spec.id!} projectId={item.projectId} requirements={spec.requirements ?? []} available={true} />}

      {showFiles ? (
        files.isLoading ? <p role="status">Exportdateien werden geladen …</p> : files.error ? <ErrorNote error={files.error as ApiError} /> : <RepoFilesView key={spec.id} files={files.data ?? []} />
      ) : (
        <SpecDocument
          spec={spec}
          renderRequirementActions={
            editable
              ? (r) => (
                  <span className="flex flex-wrap gap-1">
                    <Button
                      size="sm"
                      variant="ghost"
                      onClick={() => setScenario({ requirementId: r.id, title: '', given: '', when: '', then: '' })}
                    >
                      <Plus className="size-4" aria-hidden /> Szenario hinzufügen
                    </Button>
                    <DependencyEditor vid={spec.id} requirement={r} others={spec.requirements} />
                  </span>
                )
              : undefined
          }
          renderScenarioActions={
            editable
              ? (s, r) => (
                  <span className="flex gap-1">
                    <Button
                      size="icon"
                      variant="ghost"
                      aria-label={`Szenario „${s.title}“ bearbeiten`}
                      onClick={() =>
                        setScenario({
                          id: s.id,
                          requirementId: r.id,
                          title: s.title,
                          given: s.given,
                          when: s.when,
                          then: s.then,
                        })
                      }
                    >
                      <Pencil className="size-4" />
                    </Button>
                    <Button
                      size="icon"
                      variant="ghost"
                      aria-label={`Szenario „${s.title}“ löschen`}
                      onClick={() => deleteScenario.mutateAsync(s.id)}
                    >
                      <Trash2 className="size-4" />
                    </Button>
                  </span>
                )
              : undefined
          }
        >
          <section>
            <h2 className="text-lg font-semibold">Aufgaben zur lokalen Übergabe</h2>
            <p className="text-sm text-muted-foreground">Die Umsetzung erfolgt im lokalen Werkzeug des Entwicklers.</p>
            <ul className="mt-2 space-y-1">
              {spec.tasks?.map((t) => (
                <li key={t.id} className="flex items-center gap-2">
                  <input
                    id={`t-${t.id}`}
                    type="checkbox"
                    checked={t.done}
                    disabled={!canToggleTasks}
                    onChange={(e) => saveTask.mutateAsync({ id: t.id, text: t.text, done: e.target.checked })}
                    className="size-4"
                  />
                  <label htmlFor={`t-${t.id}`} className="flex-1 text-sm">
                    {t.text}
                  </label>
                  {editable && (
                    <Button
                      size="icon"
                      variant="ghost"
                      aria-label={`Aufgabe „${t.text}“ löschen`}
                      onClick={() => deleteTask.mutateAsync(t.id)}
                    >
                      <Trash2 className="size-4" />
                    </Button>
                  )}
                </li>
              ))}
            </ul>
            {editable && (
              <form
                className="mt-2 flex gap-2"
                onSubmit={async (e) => {
                  e.preventDefault();
                  if (newTask.trim()) {
                    await saveTask.mutateAsync({ text: newTask.trim(), done: false });
                    setNewTask('');
                  }
                }}
              >
                <Label htmlFor="newtask" className="sr-only">
                  Neue Aufgabe
                </Label>
                <Input
                  id="newtask"
                  value={newTask}
                  onChange={(e) => setNewTask(e.target.value)}
                  placeholder="Neue Aufgabe"
                  maxLength={500}
                />
                <Button type="submit" variant="outline">
                  Hinzufügen
                </Button>
              </form>
            )}
          </section>
        </SpecDocument>
      )}

      {!showFiles && spec.status === 'APPROVED' && (
        <div className="space-y-6">
          <TicketPlanPanel specVersionId={spec.id} />
          <SpecQuestions specVersionId={spec.id} />
        </div>
      )}

      {editable && (
        <div className="flex justify-end">
          <Button
            onClick={() => (cleanForSubmit ? doSubmit(false) : setConfirm(true))}
            disabled={submit.isPending}
          >
            Zur Freigabe einreichen
          </Button>
        </div>
      )}
      {!editable && spec.status === 'IN_REVIEW' && (
        <p className="text-sm">
          <Link className="text-primary underline" to={`/items/${item.key}/freigabe`}>
            Zur Freigabe →
          </Link>
        </p>
      )}

      <KnowledgeProposalAction key={item.key} purpose="RETRO" projectId={item.projectId} endpoint={`/api/work-items/${encodeURIComponent(item.key!)}/retro`} />
      <ScenarioDialog
        key={scenario?.id ?? scenario?.requirementId ?? 'none'}
        initial={scenario}
        onClose={() => setScenario(null)}
        onSave={(f) => saveScenario.mutateAsync(f)}
      />
      <SubmitDialog
        open={confirm}
        report={quality.data}
        openPoints={spec.openPoints ?? []}
        busy={submit.isPending}
        onCancel={() => setConfirm(false)}
        onConfirm={() => doSubmit(true)}
      />
    </div>
  );
}
