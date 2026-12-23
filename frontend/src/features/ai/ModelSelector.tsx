import { useId } from 'react';
import { useAiModel, type AiPurpose } from '@/api/aiModels';
import { Label } from '@/components/ui/label';

const LABELS: Record<AiPurpose, string> = {
  GRILL: 'Grill', SPEC_GENERATE: 'Spec erzeugen', ASK: 'Fragen', RETRO: 'Spec-Retro', TICKETS: 'Ticket-Ableitung',
};

export function ModelSelector({ purpose, disabled = false }: { purpose: AiPurpose; disabled?: boolean }) {
  const id = useId();
  const { catalog, selection, save } = useAiModel(purpose);
  const models = catalog.data ?? [];
  const chosen = selection.data ?? models.find((model) => model.isDefault);
  const value = chosen ? JSON.stringify([chosen.provider, chosen.model]) : '';
  const error = save.error ?? catalog.error ?? selection.error;
  return (
    <div className="space-y-1">
      <Label htmlFor={id}>Modell · {LABELS[purpose]}</Label>
      <select id={id} className="h-11 w-full rounded-md border border-input bg-background px-3 text-sm"
        value={value} disabled={disabled || save.isPending || catalog.isPending || selection.isPending || models.length === 0}
        onChange={(event) => {
          const model = models.find((entry) => JSON.stringify([entry.provider, entry.model]) === event.target.value);
          if (model) save.mutate({ provider: model.provider, model: model.model });
        }}>
        {!chosen && <option value="">{catalog.isPending ? 'Modelle werden geladen …' : 'Kein Modell verfügbar'}</option>}
        {models.map((model) => <option key={`${model.provider}/${model.model}`} value={JSON.stringify([model.provider, model.model])}>
          {model.label} · {model.provider} / {model.model}{model.isDefault ? ' (Standard)' : ''}
        </option>)}
      </select>
      <p className="text-xs text-muted-foreground" role="status">{save.isPending ? 'Modellwahl wird gespeichert …' : 'Deine Modellwahl gilt für diese Phase.'}</p>
      {error && <p role="alert" className="text-xs text-destructive">{error.message}</p>}
    </div>
  );
}
