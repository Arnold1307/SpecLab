import { BookOpen } from 'lucide-react';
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

export function Conversation({ messages, pendingId }: { messages: MessageView[]; pendingId?: string | null }) {
  return (
    <ol aria-label="Gesprächsverlauf" className="space-y-3">
      {messages.map((m) =>
        m.sender === 'AI' ? (
          <li key={m.id} className="max-w-[85%] rounded-2xl rounded-bl-sm border border-border bg-card p-3">
            <p className="text-xs font-semibold uppercase tracking-wide text-primary">KI-Sparringpartner</p>
            {m.modelRef && <p className="text-xs text-muted-foreground">{m.modelRef.provider} / {m.modelRef.model}</p>}
            <p className="mt-1">
              <Typewriter text={m.content ?? ''} animate={m.id === pendingId} />
            </p>
            {m.sources?.map((s) => (
              <SourceChip key={s} ref_={s} />
            ))}
            {m.recommendedAnswer && <p className="mt-2 rounded bg-muted p-2 text-sm"><strong>Empfohlene Antwort:</strong> {m.recommendedAnswer}</p>}
          </li>
        ) : (
          <li key={m.id} className="ml-auto max-w-[75%] rounded-2xl rounded-br-sm bg-secondary p-3 text-secondary-foreground">
            <p className="text-xs font-semibold">{m.personaName ?? 'Antwort'}</p>
            <p>{m.content}</p>
          </li>
        )
      )}
    </ol>
  );
}
