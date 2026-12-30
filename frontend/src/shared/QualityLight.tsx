import { Check, AlertTriangle, X } from 'lucide-react';
import type { QualityReport } from '@/api/types';

const LEVEL = {
  GREEN: { text: 'Grün', icon: Check, cls: 'bg-hint-bg text-hint' },
  YELLOW: { text: 'Gelb', icon: AlertTriangle, cls: 'bg-open-bg text-open' },
  RED: { text: 'Rot', icon: X, cls: 'bg-danger-bg text-danger' },
} as const;

export function QualityLight({ report }: { report: QualityReport }) {
  const overall = LEVEL[report.overall as keyof typeof LEVEL] ?? LEVEL.YELLOW;
  return (
    <section aria-label="Qualitätsampel" className="rounded-xl border border-border bg-card p-4">
      <p className={`inline-flex items-center gap-2 rounded-full px-3 py-1 text-sm font-semibold ${overall.cls}`}>
        <overall.icon className="size-4" aria-hidden /> Qualitätsampel: {overall.text}
      </p>
      <ul className="mt-3 space-y-1 text-sm">
        {report.checks?.map((c) => {
          const l = LEVEL[c.level as keyof typeof LEVEL] ?? LEVEL.YELLOW;
          return (
            <li key={c.code} className="flex items-start gap-2">
              <span className={`inline-flex items-center gap-1 rounded px-1.5 text-xs font-medium ${l.cls}`}>
                <l.icon className="size-3" aria-hidden />
                {l.text}
              </span>
              <span>
                <strong>{c.label}:</strong> {c.reason}
              </span>
            </li>
          );
        })}
      </ul>
    </section>
  );
}
