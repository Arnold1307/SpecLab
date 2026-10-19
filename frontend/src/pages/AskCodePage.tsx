import { useState } from 'react';
import { BookOpen, Code2, Send, Sparkles } from 'lucide-react';
import { toast } from 'sonner';
import { useAskTheCode, useBoard, useSpec, type AskCodeResponse } from '@/api/hooks';
import { askProject } from '@/api/knowledgeApi';
import type { ApiError } from '@/api/problem';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';
import { EmptyState } from '@/shared/EmptyState';
import { useProjectOptional } from '@/app/ProjectProvider';

const SUGGESTIONS = [
  'Wie funktioniert die Payment Retry-Logik?',
  'Wie läuft das Login im AuthService?',
  'Welche Architektur- und Code-Standards gelten im Projekt?',
];

export default function AskCodePage() {
  const projectCtx = useProjectOptional();
  const activeProject = projectCtx?.activeProject;
  const { data: board, isLoading: isBoardLoading, isError: isBoardError, error: boardError } = useBoard('ALL');
  const allCards = board?.columns.flatMap((c) => c.cards) ?? [];
  const [selectedKey, setSelectedKey] = useState<string>('');
  const activeKey = selectedKey || allCards[0]?.key || '';

  const { data: spec } = useSpec(activeKey);
  const askMutation = useAskTheCode(spec?.id ?? '');
  const [question, setQuestion] = useState('');
  const [history, setHistory] = useState<AskCodeResponse[]>([]);
  const [isAsking, setIsAsking] = useState(false);

  const pending = isAsking || askMutation.isPending;

  async function handleAsk(q: string) {
    const trimmed = q.trim();
    if (!trimmed) return;
    if (!spec?.id && !activeProject?.id) {
      toast.error('Für dieses Feature existiert noch keine Spec-Version.');
      return;
    }
    setIsAsking(true);
    try {
      let res: AskCodeResponse;
      if (activeProject?.id) {
        try {
          res = await askProject(activeProject.id, { question: trimmed, specVersionId: spec?.id });
        } catch {
          res = await askMutation.mutateAsync(trimmed);
        }
      } else {
        res = await askMutation.mutateAsync(trimmed);
      }
      setHistory((prev) => [res, ...prev]);
      setQuestion('');
    } catch (e) {
      toast.error((e as ApiError).message ?? 'Fehler bei der Anfrage');
    } finally {
      setIsAsking(false);
    }
  }

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <header className="space-y-1">
        <h1 className="text-2xl font-semibold">Frag den Code &amp; die Wissensbasis</h1>
        <p className="text-sm text-muted-foreground">
          Stelle Fragen an die Codebasis und Wissensbasis im Kontext eines Features oder Projekts – inklusive Quellverweisen.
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
          <Card>
            <CardContent className="space-y-4 pt-6">
              <div className="flex flex-wrap items-center gap-3">
                <Label htmlFor="feature-select" className="text-sm font-medium">
                  Kontext-Feature
                </Label>
                <Select
                  value={activeKey}
                  onValueChange={(val: string | null) => {
                    if (val) setSelectedKey(val);
                  }}
                >
                  <SelectTrigger id="feature-select" className="w-72">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    {allCards.map((c) => (
                      <SelectItem key={c.key} value={c.key}>
                        {c.key} · {c.title}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              </div>

              <form
                className="flex gap-2"
                onSubmit={(e) => {
                  e.preventDefault();
                  handleAsk(question);
                }}
              >
                <Label htmlFor="code-question" className="sr-only">
                  Frage an den Code
                </Label>
                <Input
                  id="code-question"
                  value={question}
                  onChange={(e) => setQuestion(e.target.value)}
                  placeholder="z. B. Wie funktioniert die Payment Retry-Logik?"
                  disabled={pending}
                />
                <Button type="submit" disabled={pending || !question.trim()}>
                  <Send className="mr-1.5 size-4" aria-hidden />
                  Fragen
                </Button>
              </form>

              <div className="flex flex-wrap items-center gap-2">
                <span className="text-xs text-muted-foreground">Beispiele:</span>
                {SUGGESTIONS.map((s) => (
                  <Button
                    key={s}
                    type="button"
                    variant="outline"
                    size="sm"
                    className="text-xs"
                    disabled={pending}
                    onClick={() => handleAsk(s)}
                  >
                    <Sparkles className="mr-1 size-3" aria-hidden />
                    {s}
                  </Button>
                ))}
              </div>
            </CardContent>
          </Card>

          <section aria-label="Antworten" className="space-y-4">
            {history.map((item, idx) => (
              <Card key={idx}>
                <CardHeader className="pb-2">
                  <CardTitle className="flex items-center justify-between text-base">
                    <span>{item.question}</span>
                    <span className="text-xs font-normal text-muted-foreground">
                      {item.model} · {item.durationMs} ms
                    </span>
                  </CardTitle>
                </CardHeader>
                <CardContent className="space-y-3">
                  <p className="whitespace-pre-line text-sm">{item.answer}</p>
                  {item.sources.length > 0 && (
                    <div className="flex flex-wrap items-center gap-2 pt-1">
                      <span className="flex items-center gap-1 text-xs font-medium text-muted-foreground">
                        Quellen:
                      </span>
                      {item.sources.map((src) => {
                        const isKb = src.startsWith('[KB]') || src.startsWith('[Spec]');
                        return (
                          <span
                            key={src}
                            className="inline-flex items-center gap-1 rounded bg-muted px-2 py-0.5 text-xs font-mono"
                          >
                            {isKb ? (
                              <BookOpen className="size-3 text-primary" aria-hidden />
                            ) : (
                              <Code2 className="size-3 text-muted-foreground" aria-hidden />
                            )}
                            {src}
                          </span>
                        );
                      })}
                    </div>
                  )}
                </CardContent>
              </Card>
            ))}
          </section>
        </>
      )}
    </div>
  );
}
