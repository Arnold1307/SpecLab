import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import type { ApiError } from '@/api/problem';

export function ErrorNote({ error, onRetry }: { error: ApiError | Error | null | undefined; onRetry?: () => void }) {
  if (!error) return null;
  const title = 'title' in error ? (error as ApiError).title : 'Fehler';
  return (
    <Alert role="alert" className="border-danger bg-danger-bg text-danger">
      <AlertTitle>{title}</AlertTitle>
      <AlertDescription className="flex items-center gap-3">
        <span>{error.message}</span>
        {onRetry && <Button size="sm" variant="outline" onClick={onRetry}>Erneut versuchen</Button>}
      </AlertDescription>
    </Alert>
  );
}
