import { useState } from 'react';
import { toast } from 'sonner';
import { useDemoStatus, useResetDemo } from '@/api/hooks';
import { Button } from '@/components/ui/button';
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog';

export default function DemoPage() {
  const { data } = useDemoStatus();
  const reset = useResetDemo();
  const [confirm, setConfirm] = useState(false);

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <h1 className="text-2xl font-semibold">Demo &amp; Einstellungen</h1>
      <section className="rounded-xl border border-border bg-card p-5">
        <h2 className="font-semibold">KI-Partner</h2>
        {data && (
          <p className="mt-1">
            {data.ai.scripted
              ? 'Skript-Modus: vorbereitete Antworten, keine Kosten, kein Internet nötig.'
              : `Aktiv: ${data.ai.provider} · Modell ${data.ai.model}`}
          </p>
        )}
      </section>
      <section className="rounded-xl border border-border bg-card p-5">
        <h2 className="mb-2 font-semibold">Letzte KI-Aufrufe</h2>
        <table className="w-full text-left text-sm">
          <thead>
            <tr>
              <th scope="col">Zweck</th>
              <th scope="col">Status</th>
              <th scope="col">Dauer</th>
              <th scope="col">Zeit</th>
            </tr>
          </thead>
          <tbody>
            {data?.recentCalls?.map((c, i) => (
              <tr key={i} className="border-t border-border">
                <td>{c.purpose}</td>
                <td>{c.status}</td>
                <td>{c.latencyMs} ms</td>
                <td>{c.at ? new Date(c.at).toLocaleTimeString('de-DE') : ''}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </section>
      <section className="rounded-xl border border-border bg-card p-5">
        <h2 className="font-semibold">Demo zurücksetzen</h2>
        <p className="text-sm text-muted-foreground">
          Stellt die Beispieldaten (ACME, 22 Karten, 6 offene Tickets) wieder her. Alles, was in der Demo angelegt wurde, geht verloren.
        </p>
        <Button className="mt-3" variant="outline" onClick={() => setConfirm(true)}>
          Demo zurücksetzen
        </Button>
      </section>
      <Dialog open={confirm} onOpenChange={setConfirm}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Wirklich alles zurücksetzen?</DialogTitle>
            <DialogDescription>
              Alle in der Demo angelegten Features, Specs und Freigaben werden gelöscht.
            </DialogDescription>
          </DialogHeader>
          <DialogFooter>
            <Button variant="ghost" onClick={() => setConfirm(false)}>
              Abbrechen
            </Button>
            <Button
              disabled={reset.isPending}
              onClick={async () => {
                await reset.mutateAsync();
                setConfirm(false);
                toast.success('Demo zurückgesetzt.');
              }}
            >
              Ja, alles zurücksetzen
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  );
}
