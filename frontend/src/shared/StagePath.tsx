import { Check } from 'lucide-react';
import type { Stage } from '@/api/types';

const STAGES: { stage: Stage; label: string; meaning: string; next: string | null }[] = [
  {
    stage: 'DRAFT',
    label: 'Entwurf',
    meaning: 'Die Spec wird in der Werkstatt erarbeitet.',
    next: 'Spec fertigstellen und im Tab „Freigabe“ zur Freigabe einreichen.',
  },
  {
    stage: 'APPROVAL',
    label: 'Freigabe',
    meaning: 'Die Spec wartet auf die Freigabe durch RE und Dev.',
    next: 'Im Tab „Freigabe“ die Entscheidung abwarten bzw. abschließen.',
  },
  {
    stage: 'IMPLEMENTATION',
    label: 'Umsetzung',
    meaning: 'Die freigegebene Spec wird umgesetzt.',
    next: 'Nach der Umsetzung in Dev-Test verschieben.',
  },
  {
    stage: 'DEV_TEST',
    label: 'Dev-Test',
    meaning: 'Die Umsetzung wird im Dev-Test geprüft.',
    next: 'Auf Dev-Staging deployen.',
  },
  {
    stage: 'STAGING',
    label: 'Dev-Staging',
    meaning: 'Das Feature läuft auf der Staging-Umgebung und wird abgenommen.',
    next: 'Im Tab „Release“ nach Production freigeben.',
  },
  {
    stage: 'PRODUCTION',
    label: 'Production',
    meaning: 'Das Feature ist live.',
    next: null,
  },
];

const CANONICAL_STAGE_MAP: Partial<Record<Stage, Stage>> = {
  APPROVED: 'APPROVAL',
  IN_DEMO: 'DEV_TEST',
  DEMO_DONE: 'DEV_TEST',
  IN_ACCEPTANCE: 'STAGING',
  ACCEPTED: 'STAGING',
  RELEASED: 'PRODUCTION',
  ARCHIVED: 'PRODUCTION',
};

/** Zeigt, in welcher Phase das Feature steckt, was dort passiert und was als Nächstes kommt. */
export function StagePath({ stage }: { stage?: Stage }) {
  const canonicalStage = stage ? (CANONICAL_STAGE_MAP[stage] ?? stage) : undefined;
  const idx = canonicalStage ? STAGES.findIndex((s) => s.stage === canonicalStage) : -1;
  const current = idx >= 0 ? STAGES[idx] : undefined;

  return (
    <div className="space-y-2">
      <ol aria-label="Phasen des Features" className="flex flex-wrap items-center gap-1 text-sm">
        {STAGES.map((s, i) => (
          <li
            key={s.stage}
            aria-current={i === idx ? 'step' : undefined}
            className={`flex items-center gap-1.5 rounded-full px-3 py-1 ${
              i === idx
                ? 'bg-primary font-semibold text-primary-foreground'
                : i < idx
                  ? 'bg-secondary text-secondary-foreground'
                  : 'bg-muted text-muted-foreground'
            }`}
          >
            {i < idx ? (
              <>
                <Check className="size-3" aria-hidden />
                <span className="sr-only">erledigt: </span>
              </>
            ) : (
              <span className="text-xs opacity-70" aria-hidden>
                {i + 1}
              </span>
            )}
            {s.label}
          </li>
        ))}
      </ol>
      {current && (
        <p className="rounded-lg bg-muted px-3 py-2 text-sm">
          <span className="font-semibold">Phase {idx + 1} von {STAGES.length}: {current.label}.</span> {current.meaning}
          {current.next ? (
            <>
              {' '}
              <span className="font-medium">Nächster Schritt:</span> {current.next}
            </>
          ) : null}
        </p>
      )}
    </div>
  );
}
