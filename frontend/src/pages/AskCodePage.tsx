import { useState } from 'react';
import { useSearchParams } from 'react-router';
import { useMutation, useQuery } from '@tanstack/react-query';
import { askProject, listReleasedSpecs, type AskResponse } from '@/api/knowledgeApi';
import { useProjectOptional } from '@/app/projectContext';
import { ModelSelector } from '@/features/ai/ModelSelector';
import { useModelSelectionPending } from '@/api/aiModels';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';

export default function AskCodePage() {
  const projectId = useProjectOptional()?.activeProject?.id;
  return <ProjectAsk key={projectId ?? 'none'} projectId={projectId} />;
}

function ProjectAsk({ projectId }: { projectId?: string }) {
  const [params, setParams] = useSearchParams();
  const requestedProject = params.get('projectId');
  const projectMatches = !requestedProject || requestedProject === projectId;
  const specVersionId = projectMatches ? params.get('specVersionId') ?? '' : '';
  const [question, setQuestion] = useState('');
  const [history, setHistory] = useState<(AskResponse & { context: string })[]>([]);
  const modelSaving = useModelSelectionPending();
  const specs = useQuery({ queryKey: ['released-specs', projectId], enabled: !!projectId,
    queryFn: () => listReleasedSpecs(projectId!),
  });
  const selected = specs.data?.find((spec) => spec.specVersionId === specVersionId);
  const ask = useMutation({
    mutationFn: async () => {
      const context = selected?.title ?? (specVersionId ? `Spec-Version ${specVersionId}` : 'Aktueller Projektkontext');
      const answer = await askProject(projectId!, { question: question.trim(), specVersionId: specVersionId || undefined });
      return { ...answer, context };
    },
    onSuccess: (answer) => { setHistory((previous) => [answer, ...previous]); setQuestion(''); },
  });
  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <header className="space-y-1">
        <h1 className="text-2xl font-semibold">/ask · Code &amp; Wissensbasis</h1>
        <p className="text-sm text-muted-foreground">Fragen zum ausgewählten Projekt, mit Quellen und ausdrücklich gewähltem Versionskontext.</p>
      </header>
      {!projectId ? <p>Bitte wähle ein Projekt aus.</p> : <>
        {!projectMatches && <p role="alert" className="text-sm text-destructive">Der Versionslink gehört zu einem anderen Projekt. Wähle das passende Projekt aus.</p>}
        <Card><CardContent className="space-y-4 pt-6">
          <ModelSelector purpose="ASK" disabled={ask.isPending} />
          <div className="space-y-1">
            <Label htmlFor="ask-context">Versionskontext</Label>
            <select id="ask-context" className="h-11 w-full rounded-md border border-input bg-background px-3 text-sm"
              value={specVersionId} disabled={ask.isPending} onChange={(event) => {
                setParams(event.target.value ? { projectId, specVersionId: event.target.value } : {});
              }}>
              <option value="">Aktueller Projektkontext</option>
              {specVersionId && !selected && <option value={specVersionId}>Spec-Version {specVersionId}</option>}
              {specs.data?.filter((spec) => spec.specVersionId).map((spec) => <option key={spec.id} value={spec.specVersionId!}>{spec.title}</option>)}
            </select>
          </div>
          {specs.error && <p role="alert" className="text-sm text-destructive">Versionskontext konnte nicht geladen werden: {specs.error.message}</p>}
          {specVersionId && !selected?.commitSha && <p role="note" className="text-sm text-muted-foreground">Kein eindeutiger historischer Code-Stand belegt. Die Antwort muss fehlenden Versionskontext ausweisen.</p>}
          {selected?.commitSha && <p className="break-all text-xs text-muted-foreground">Referenzierter Commit: {selected.commitSha}</p>}
          <form className="flex gap-2" onSubmit={(event) => { event.preventDefault(); if (question.trim() && projectMatches && !ask.isPending && !modelSaving) ask.mutate(); }}>
            <Label htmlFor="project-question" className="sr-only">Frage zum Projekt</Label>
            <Input id="project-question" value={question} onChange={(event) => setQuestion(event.target.value)} disabled={ask.isPending} placeholder="Welche Entscheidungen gelten für diese Spec?" maxLength={4000} />
            <Button type="submit" disabled={!question.trim() || ask.isPending || !projectMatches || modelSaving}>{ask.isPending ? 'Antwort wird erstellt …' : 'Fragen'}</Button>
          </form>
          {ask.error && <p role="alert" className="text-sm text-destructive">{ask.error.message}</p>}
        </CardContent></Card>
        <section aria-label="Antworten" className="space-y-4" aria-live="polite">
          {history.map((item, index) => <Card key={index}>
            <CardHeader><CardTitle className="text-base">{item.question}</CardTitle>
              <p className="text-xs text-muted-foreground">{item.context} · {item.modelRef ? `${item.modelRef.provider} / ${item.modelRef.model}` : item.model} · {item.durationMs} ms</p>
            </CardHeader>
            <CardContent className="space-y-3">
              {!!item.warnings?.length && <div role="note" className="rounded bg-muted p-3 text-sm"><h3 className="font-semibold">Kontextgrenzen</h3><ul className="list-disc pl-5">{item.warnings.map((warning, i) => <li key={i}>{warning}</li>)}</ul></div>}
              <p className="whitespace-pre-line text-sm">{item.answer}</p>
              <h3 className="text-sm font-semibold">Quellen</h3>
              {item.sources.length ? <ul className="space-y-1 text-xs">{item.sources.map((source, i) => <li className="break-all rounded bg-muted p-2" key={i}>{source}</li>)}</ul>
                : <p className="text-sm text-muted-foreground">Keine prüfbaren Quellen geliefert. Antwort als unbelegt behandeln.</p>}
              {!!item.assumptions?.length && <div><h3 className="text-sm font-semibold">Annahmen</h3><ul className="list-disc pl-5 text-sm">{item.assumptions.map((assumption, i) => <li key={i}>{assumption}</li>)}</ul></div>}
            </CardContent>
          </Card>)}
        </section>
      </>}
    </div>
  );
}
