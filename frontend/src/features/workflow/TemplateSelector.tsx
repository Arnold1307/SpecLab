import { errorMessage } from '@/api/problem';
import { useState } from 'react';
import { Copy, Check, FileCode, Layers } from 'lucide-react';
import { useWorkflowTemplates, useCloneWorkflowTemplate } from '@/api/workflowHooks';
import type { WorkflowTemplate, WorkflowTemplateDefinition } from '@/api/workflowTypes';
import { Button } from '@/components/ui/button';
import { ErrorNote } from '@/shared/ErrorNote';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Skeleton } from '@/components/ui/skeleton';

export type TemplateSelectorProps = {
  selectedTemplateKey?: string;
  onSelectTemplate: (templateKey: string) => void;
  allowClone?: boolean;
  className?: string;
};

export function TemplateSelector({
  selectedTemplateKey,
  onSelectTemplate,
  allowClone = true,
  className = '',
}: TemplateSelectorProps) {
  const { data: templates = [], isLoading, error, refetch } = useWorkflowTemplates();
  const [cloneTarget, setCloneTarget] = useState<WorkflowTemplate | null>(null);
  const [newKey, setNewKey] = useState('');
  const [newName, setNewName] = useState('');
  const [cloneError, setCloneError] = useState<string | null>(null);

  const cloneMutation = useCloneWorkflowTemplate();

  const handleOpenClone = (tpl: WorkflowTemplate, e: React.MouseEvent) => {
    e.stopPropagation();
    setCloneTarget(tpl);
    setNewKey(`${tpl.templateKey}-custom`);
    setNewName(`${tpl.name} (Kopie)`);
    setCloneError(null);
  };

  const handleConfirmClone = async () => {
    if (!cloneTarget || !newKey.trim() || !newName.trim()) return;

    try {
      const cloned = await cloneMutation.mutateAsync({
        templateId: cloneTarget.id,
        payload: {
          newTemplateKey: newKey.trim(),
          newKey: newKey.trim(),
          newName: newName.trim(),
          newVersion: '1.0',
        },
      });
      setCloneTarget(null);
      onSelectTemplate(cloned.templateKey);
    } catch (err) {
      setCloneError(errorMessage(err) || 'Fehler beim Klonen des Templates.');
    }
  };

  const parseStageCount = (definitionStr: string): number => {
    try {
      const parsed: WorkflowTemplateDefinition = JSON.parse(definitionStr);
      return parsed.stages?.length ?? 0;
    } catch {
      return 0;
    }
  };

  if (isLoading) {
    return (
      <div className="grid gap-3 sm:grid-cols-2">
        <Skeleton className="h-28 w-full rounded-lg" />
        <Skeleton className="h-28 w-full rounded-lg" />
      </div>
    );
  }

  if (error) {
    return (
      <div className="space-y-2 text-xs">
        <p className="font-medium text-destructive">Templates konnten nicht geladen werden.</p>
        <ErrorNote error={error} onRetry={() => void refetch()} />
      </div>
    );
  }

  return (
    <div className={`space-y-3 ${className}`} data-testid="template-selector">
      <div className="flex items-center justify-between">
        <Label className="text-xs font-semibold uppercase tracking-wider text-muted-foreground">
          Workflow-Vorlage wählen
        </Label>
        <span className="text-xs text-muted-foreground">
          {templates.length} Vorlagen verfügbar
        </span>
      </div>

      <div role="radiogroup" aria-label="Workflow-Vorlagen" className="grid gap-3 sm:grid-cols-2">
        {templates.map((tpl) => {
          const isSelected = selectedTemplateKey === tpl.templateKey;
          const stageCount = parseStageCount(tpl.definition);

          return (
            <div
              key={tpl.id}
              className={`relative flex flex-col justify-between rounded-lg border p-4 text-left transition-all ${
                isSelected
                  ? 'border-primary bg-primary/5 ring-2 ring-primary/40 shadow-sm'
                  : 'border-border bg-card hover:bg-muted/40'
              }`}
            >
              <div
                role="radio"
                aria-checked={isSelected}
                tabIndex={0}
                onClick={() => onSelectTemplate(tpl.templateKey)}
                onKeyDown={(e) => {
                  if (e.key === ' ' || e.key === 'Enter') {
                    e.preventDefault();
                    onSelectTemplate(tpl.templateKey);
                  }
                }}
                className="cursor-pointer focus:outline-none focus-visible:ring-2 focus-visible:ring-primary rounded"
              >
                <div className="flex items-start justify-between gap-2">
                  <div className="font-semibold text-sm flex items-center gap-1.5">
                    <FileCode className="size-4 text-primary shrink-0" aria-hidden />
                    <span>{tpl.name}</span>
                  </div>
                  {isSelected && (
                    <span className="flex size-5 items-center justify-center rounded-full bg-primary text-primary-foreground">
                      <Check className="size-3" aria-hidden />
                    </span>
                  )}
                </div>

                <div className="mt-2 flex items-center gap-2 text-xs text-muted-foreground">
                  <span className="rounded bg-muted px-1.5 py-0.5 font-mono text-[11px]">
                    {tpl.templateKey}
                  </span>
                  <span>· v{tpl.version}</span>
                  {stageCount > 0 && (
                    <span className="inline-flex items-center gap-1">
                      <Layers className="size-3" aria-hidden />
                      {stageCount} Phasen
                    </span>
                  )}
                </div>
              </div>

              {allowClone && (
                <div className="mt-4 flex items-center justify-end border-t border-border/60 pt-2">
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    onClick={(e) => handleOpenClone(tpl, e)}
                    className="h-6 gap-1 px-2 text-xs text-muted-foreground hover:text-foreground"
                  >
                    <Copy className="size-3" aria-hidden />
                    Duplizieren
                  </Button>
                </div>
              )}
            </div>
          );
        })}
      </div>

      {/* Clone Dialog */}
      <Dialog open={Boolean(cloneTarget)} onOpenChange={(open) => !open && setCloneTarget(null)}>
        <DialogContent data-testid="clone-template-dialog" className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle>Vorlage duplizieren</DialogTitle>
            <DialogDescription>
              Erstelle eine anpassbare Kopie von "{cloneTarget?.name}".
            </DialogDescription>
          </DialogHeader>

          <div className="space-y-3 py-2 text-sm">
            <div className="space-y-1">
              <Label htmlFor="clone-name">Name der neuen Vorlage</Label>
              <Input
                id="clone-name"
                value={newName}
                onChange={(e) => setNewName(e.target.value)}
                placeholder="z. B. Standard-Freigabe (Team Alpha)"
              />
            </div>

            <div className="space-y-1">
              <Label htmlFor="clone-key">Template-Schlüssel (Key)</Label>
              <Input
                id="clone-key"
                value={newKey}
                onChange={(e) => setNewKey(e.target.value)}
                placeholder="z. B. standard-team-alpha"
              />
            </div>

            {cloneError && (
              <p className="text-xs text-destructive">{cloneError}</p>
            )}
          </div>

          <DialogFooter>
            <Button
              type="button"
              variant="ghost"
              onClick={() => setCloneTarget(null)}
              disabled={cloneMutation.isPending}
            >
              Abbrechen
            </Button>
            <Button
              type="button"
              onClick={handleConfirmClone}
              disabled={!newName.trim() || !newKey.trim() || cloneMutation.isPending}
            >
              {cloneMutation.isPending ? 'Klone...' : 'Vorlage erstellen'}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}
