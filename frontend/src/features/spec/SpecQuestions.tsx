import { useState, type FormEvent } from 'react';
import { useAnswerQuestion, useAskQuestion, useQuestions } from '@/api/specPlanApi';
import { usePersona } from '@/app/PersonaProvider';
import { Button } from '@/components/ui/button';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { ErrorNote } from '@/shared/ErrorNote';

/** Rückfragen zu einer freigegebenen Spec. Eine Rückfrage ändert die Version nicht. */
export function SpecQuestions({ specVersionId }: { specVersionId: string }) {
  const questions = useQuestions(specVersionId);
  const ask = useAskQuestion(specVersionId);
  const answer = useAnswerQuestion(specVersionId);
  const { persona } = usePersona();
  const canAnswer = persona?.role === 'PO' || persona?.role === 'BA';
  const canAsk = persona?.role === 'DEV';
  const [text, setText] = useState('');
  const [drafts, setDrafts] = useState<Record<string, string>>({});

  const submitQuestion = (e: FormEvent) => {
    e.preventDefault();
    void ask.mutateAsync(text).then(() => setText(''), () => undefined);
  };

  return (
    <section aria-labelledby="spec-questions-heading" className="space-y-3">
      <h3 id="spec-questions-heading" className="font-semibold">Rückfragen</h3>
      <ErrorNote error={questions.error} />
      <ul className="space-y-2">
        {questions.data?.map((q) => (
          <li key={q.id} className="rounded-md border p-3">
            <div className="flex items-center justify-between gap-2">
              <span>{q.text}</span>
              <span className="text-sm">{q.status === 'OPEN' ? 'Offen' : 'Beantwortet'}</span>
            </div>
            {q.status === 'ANSWERED' && q.answer && <p className="mt-1 text-sm">{q.answer}</p>}
            {q.status === 'OPEN' && canAnswer && (
              <form
                className="mt-2 space-y-2"
                onSubmit={(e) => {
                  e.preventDefault();
                  void answer.mutateAsync({ id: q.id, answer: drafts[q.id] ?? '' }).then(() => undefined, () => undefined);
                }}
              >
                <Label htmlFor={`answer-${q.id}`}>Antwort</Label>
                <Textarea
                  id={`answer-${q.id}`}
                  value={drafts[q.id] ?? ''}
                  onChange={(e) => setDrafts({ ...drafts, [q.id]: e.target.value })}
                />
                <Button type="submit" size="sm">Antwort speichern</Button>
              </form>
            )}
          </li>
        ))}
      </ul>
      {canAsk && (
        <form onSubmit={submitQuestion} className="space-y-2">
          <Label htmlFor="new-question">Neue Rückfrage</Label>
          <Textarea id="new-question" value={text} onChange={(e) => setText(e.target.value)} />
          <Button type="submit" size="sm" disabled={!text.trim() || ask.isPending}>Frage stellen</Button>
        </form>
      )}
      <ErrorNote error={ask.error} />
      <ErrorNote error={answer.error} />
    </section>
  );
}
