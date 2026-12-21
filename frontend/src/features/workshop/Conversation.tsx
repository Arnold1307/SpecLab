import { BookOpen, Sparkles } from 'lucide-react';
import type { MessageView } from '@/api/types';
import { Tooltip, TooltipContent, TooltipTrigger } from '@/components/ui/tooltip';
import { Typewriter } from './Typewriter';

function SourceChip({ ref_ }: { ref_: string }) {
  const [path, commit] = ref_.split('@');
  const file = path.split('/').pop();
  return (
    <Tooltip>
      <TooltipTrigger
        type="button"
        className="mt-2 flex items-center gap-1 rounded border-l-4 border-hint bg-hint-bg px-2 py-1 text-xs text-hint"
      >
        <BookOpen className="size-3" aria-hidden /> Quelle: {commit ? `${file} · ${commit}` : ref_}
      </TooltipTrigger>
      <TooltipContent>{commit ? `${path}, Stand Commit ${commit}` : ref_}</TooltipContent>
    </Tooltip>
  );
}

/**
 * Gesprächsverlauf im Stil eines Chat-Fensters: KI-Antworten als Fließtext links,
 * eigene Antworten als Blase rechts, alles in einer zentrierten Spalte.
 */
export function Conversation({ messages, pendingId }: { messages: MessageView[]; pendingId?: string | null }) {
  return (
    <ol aria-label="Gesprächsverlauf" className="space-y-6">
      {messages.map((m) =>
        m.sender === 'AI' ? (
          <li key={m.id} className="flex gap-3">
            <span
              aria-hidden
              className="mt-0.5 flex size-7 shrink-0 items-center justify-center rounded-full bg-primary/10 text-primary"
            >
              <Sparkles className="size-4" />
            </span>
            <div className="min-w-0 flex-1 space-y-1">
              <p className="text-xs font-semibold text-muted-foreground">
                KI-Sparringpartner
                {m.modelRef && <span className="font-normal"> · {m.modelRef.provider} / {m.modelRef.model}</span>}
              </p>
              <p className="whitespace-pre-wrap leading-relaxed">
                <Typewriter text={m.content ?? ''} animate={m.id === pendingId} />
              </p>
              {m.sources?.map((s) => (
                <SourceChip key={s} ref_={s} />
              ))}
              {m.recommendedAnswer && (
                <p className="rounded-lg bg-muted p-2 text-sm">
                  <strong>Empfohlene Antwort:</strong> {m.recommendedAnswer}
                </p>
              )}
            </div>
          </li>
        ) : (
          <li key={m.id} className="flex flex-col items-end gap-1">
            <p className="text-xs font-semibold text-muted-foreground">{m.personaName ?? 'Antwort'}</p>
            <p className="max-w-[80%] whitespace-pre-wrap rounded-3xl bg-secondary px-4 py-2.5 text-secondary-foreground">
              {m.content}
            </p>
          </li>
        )
      )}
    </ol>
  );
}
