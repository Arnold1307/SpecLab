import type { Step } from '@/api/types';

const STEPS: { step: Step; label: string }[] = [
  { step: 'UNDERSTAND', label: '① Verstehen' },
  { step: 'CHALLENGE', label: '② Auf Herz & Nieren prüfen' },
  { step: 'GENERATE', label: '③ Spec erzeugen' },
  { step: 'HANDOVER', label: '④ Zur Freigabe' },
];

export function StepPath({ step }: { step: Step }) {
  const idx = STEPS.findIndex((s) => s.step === step);
  return (
    <ol aria-label="Schritte der Werkstatt" className="flex flex-wrap items-center gap-2 text-sm">
      {STEPS.map((s, i) => (
        <li
          key={s.step}
          aria-current={i === idx ? 'step' : undefined}
          className={`rounded-full px-3 py-1 ${
            i === idx
              ? 'bg-primary text-primary-foreground'
              : i < idx
                ? 'bg-secondary text-secondary-foreground'
                : 'bg-muted text-muted-foreground'
          }`}
        >
          {s.label}
        </li>
      ))}
    </ol>
  );
}
