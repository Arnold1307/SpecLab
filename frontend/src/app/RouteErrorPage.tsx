import { useEffect } from 'react';
import { Link, useRouteError } from 'react-router';
import { Button } from '@/components/ui/button';
import { isStaleChunkError, RELOAD_KEY, RELOAD_WINDOW_MS } from './staleChunk';

export function RouteErrorPage() {
  const error = useRouteError();
  const details = error instanceof Error ? error.message : null;

  useEffect(() => {
    console.error('Die angeforderte Seite konnte nicht geladen werden.', error);
    if (!isStaleChunkError(error)) return;
    // Höchstens einmal pro Zeitfenster neu laden, damit keine Schleife entsteht.
    const last = Number(sessionStorage.getItem(RELOAD_KEY) ?? 0);
    if (Date.now() - last > RELOAD_WINDOW_MS) {
      sessionStorage.setItem(RELOAD_KEY, String(Date.now()));
      window.location.reload();
    }
  }, [error]);

  return (
    <main className="mx-auto flex min-h-screen max-w-2xl flex-col items-start justify-center gap-4 px-6 py-12">
      <div role="alert" className="space-y-2">
        <h1 className="text-2xl font-semibold">Diese Seite konnte nicht geladen werden</h1>
        <p className="text-muted-foreground">
          Beim Laden der Seite ist ein Fehler aufgetreten. Versuche es erneut oder kehre zur Startseite zurück.
        </p>
      </div>
      {details && (
        <details className="w-full rounded-md border p-3 text-sm">
          <summary className="cursor-pointer font-medium">Technische Details</summary>
          <pre className="mt-2 overflow-auto whitespace-pre-wrap text-muted-foreground">{details}</pre>
        </details>
      )}
      <div className="flex flex-wrap gap-2">
        <Button onClick={() => window.location.reload()}>Erneut versuchen</Button>
        <Button variant="outline" render={<Link to="/" />}>Zur Startseite</Button>
      </div>
    </main>
  );
}
