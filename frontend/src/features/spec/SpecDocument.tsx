import type { ReactNode } from 'react';
import ReactMarkdown from 'react-markdown';
import type { RequirementView, ScenarioView, SpecView } from '@/api/types';
import { InfoTip } from '@/shared/InfoTip';

export function SpecDocument({
  spec,
  renderRequirementActions,
  renderScenarioActions,
  children,
}: {
  spec: SpecView;
  renderRequirementActions?: (r: RequirementView) => ReactNode;
  renderScenarioActions?: (s: ScenarioView, r: RequirementView) => ReactNode;
  children?: ReactNode;
}) {
  return (
    <article className="space-y-6 rounded-xl border border-border bg-card p-6">
      <section>
        <h2 className="text-lg font-semibold">Warum</h2>
        <p className="whitespace-pre-line">{spec.why}</p>
      </section>
      <section>
        <h2 className="text-lg font-semibold">Was ändert sich</h2>
        <p className="whitespace-pre-line">{spec.what}</p>
      </section>
      <section className="space-y-4">
        <h2 className="flex items-center gap-2 text-lg font-semibold">
          Anforderungen
          <InfoTip label="Szenario">
            Ein Szenario beschreibt ein prüfbares Beispiel: Angenommen (Ausgangslage), Wenn (Auslöser), Dann (erwartetes
            Ergebnis). Daraus entstehen später die Tests.
          </InfoTip>
        </h2>
        {spec.requirements?.map((r) => (
          <div key={r.id} id={`req-${r.id}`} className="rounded-lg border border-border p-4">
            <div className="flex items-start justify-between gap-2">
              <div>
                <h3 className="font-semibold">{r.title}</h3>
                <div className="prose prose-sm max-w-none whitespace-pre-line"><ReactMarkdown>{r.text ?? ''}</ReactMarkdown></div>
              </div>
              {renderRequirementActions?.(r)}
            </div>
            {r.sources && r.sources.length > 0 && (
              <p className="mt-2 text-xs text-muted-foreground">Quellen: {r.sources.join(', ')}</p>
            )}
            <ul className="mt-3 space-y-3">
              {r.scenarios?.map((s) => (
                <li key={s.id} id={`sc-${s.id}`} className="rounded-md bg-muted p-3">
                  <div className="flex items-start justify-between gap-2">
                    <p className="font-medium">
                      Szenario: {s.title}
                      {s.origin === 'MANUAL' && <span className="ml-2 text-xs text-muted-foreground">(von Hand)</span>}
                    </p>
                    {renderScenarioActions?.(s, r)}
                  </div>
                  <dl className="mt-1 grid grid-cols-[7rem_1fr] gap-x-2 text-sm">
                    <dt className="font-semibold text-muted-foreground">Angenommen</dt>
                    <dd>{s.given}</dd>
                    <dt className="font-semibold text-muted-foreground">Wenn</dt>
                    <dd>{s.when}</dd>
                    <dt className="font-semibold text-muted-foreground">Dann</dt>
                    <dd>{s.then}</dd>
                  </dl>
                </li>
              ))}
            </ul>
          </div>
        ))}
      </section>
      {spec.assumptions && spec.assumptions.length > 0 && (
        <section>
          <h2 className="text-lg font-semibold">Annahmen</h2>
          <ul className="list-disc pl-5 text-sm">
            {spec.assumptions.map((a) => (
              <li key={a}>{a}</li>
            ))}
          </ul>
        </section>
      )}
      <section>
        <h2 className="text-lg font-semibold">Spec-Kontext, Quellen &amp; Annahmen</h2>
        <div className="prose prose-sm max-w-none">
          <ReactMarkdown>{spec.designMd ?? ''}</ReactMarkdown>
        </div>
      </section>
      {children}
    </article>
  );
}
