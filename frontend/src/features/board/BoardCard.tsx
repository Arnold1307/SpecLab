import { Link } from 'react-router';
import { useDraggable } from '@dnd-kit/core';
import { GripVertical } from 'lucide-react';
import type { CardView } from '@/api/types';
import { PersonaAvatar } from '@/shared/PersonaAvatar';

const TYPE_STYLE: Record<string, string> = {
  FEATURE: 'border-l-primary',
  REFACTOR: 'border-l-sky-600',
  BUGFIX: 'border-l-danger',
  SECURITY: 'border-l-amber-600',
};
const TYPE_LABEL: Record<string, string> = {
  FEATURE: 'Feature',
  REFACTOR: 'Refactor',
  BUGFIX: 'Bugfix',
  SECURITY: 'Security',
};

/**
 * Die ganze Karte ist mit der Maus ziehbar (Zeigerbewegung über 5 px startet das Ziehen,
 * ein einfacher Klick öffnet weiterhin das Feature). Tastatur: der Griff nimmt die Karte auf.
 */
export function BoardCard({ card, stage, draggable }: { card: CardView; stage: string; draggable: boolean }) {
  const { attributes, listeners, setNodeRef, transform, isDragging } = useDraggable({
    id: card.key,
    data: { stage },
    disabled: !draggable,
  });
  // Tastatursteuerung hängt am Griff; der Rest der Listener (Zeiger) liegt auf der ganzen Karte.
  const { onKeyDown, ...pointerListeners } = (listeners ?? {}) as Record<string, unknown>;
  const style = transform ? { transform: `translate(${transform.x}px, ${transform.y}px)` } : undefined;
  return (
    <div
      ref={setNodeRef}
      style={style}
      {...(draggable ? pointerListeners : {})}
      className={`rounded-lg border border-l-4 border-border bg-card p-2 text-sm shadow-sm ${TYPE_STYLE[card.category] ?? 'border-l-primary'} ${
        draggable ? 'cursor-grab select-none active:cursor-grabbing' : ''
      } ${isDragging ? 'opacity-60 shadow-lg ring-2 ring-primary/40' : ''}`}
    >
      <div className="flex items-start gap-1">
        {draggable && (
          <button
            type="button"
            {...attributes}
            onKeyDown={onKeyDown as React.KeyboardEventHandler<HTMLButtonElement> | undefined}
            aria-label={`${card.key} verschieben`}
            className="mt-0.5 cursor-grab rounded text-muted-foreground focus-visible:ring-2 focus-visible:ring-ring"
          >
            <GripVertical className="size-4" aria-hidden />
          </button>
        )}
        <Link to={`/items/${card.key}`} className="flex-1 hover:underline" draggable={false}>
          <span className="block text-xs text-muted-foreground">
            {card.key} · {TYPE_LABEL[card.category] ?? card.category}
          </span>
          <span className="block font-medium">{card.title}</span>
        </Link>
      </div>
      <div className="mt-2 flex items-center justify-between">
        <span className="text-xs text-muted-foreground">{card.stageHint}</span>
        <span className="flex -space-x-1">
          {card.responsible?.map((p) => (
            <PersonaAvatar key={p.id} persona={p} />
          ))}
        </span>
      </div>
    </div>
  );
}
