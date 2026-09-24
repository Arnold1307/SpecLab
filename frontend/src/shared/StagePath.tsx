import { Check } from 'lucide-react';
import type { Stage } from '@/api/types';

export const STAGES: { stage: Stage; label: string }[] = [
  { stage: 'DRAFT', label: 'Entwurf' },
  { stage: 'APPROVAL', label: 'Freigabe' },
  { stage: 'IMPLEMENTATION', label: 'Umsetzung' },
  { stage: 'DEV_TEST', label: 'Dev-Test' },
  { stage: 'STAGING', label: 'Dev-Staging' },
  { stage: 'PRODUCTION', label: 'Production' },
];

export function StagePath({ stage }: { stage: Stage }) {
  const idx = STAGES.findIndex((s) => s.stage === stage);
  return (
    <ol aria-label="Status" className="flex flex-wrap items-center gap-1 text-sm">
      {STAGES.map((s, i) => (
        <li
          key={s.stage}
          aria-current={i === idx ? 'step' : undefined}
          className={`flex items-center gap-1 rounded-full px-3 py-1 ${
            i === idx
              ? 'bg-primary text-primary-foreground'
              : i < idx
                ? 'bg-secondary text-secondary-foreground'
                : 'bg-muted text-muted-foreground'
          }`}
        >
          {i < idx && (
            <>
              <Check className="size-3" aria-hidden />
              <span className="sr-only">erledigt: </span>
            </>
          )}
          {s.label}
        </li>
      ))}
    </ol>
  );
}
