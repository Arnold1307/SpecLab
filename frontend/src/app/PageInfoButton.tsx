import { useState } from 'react';
import { useLocation } from 'react-router';
import { Button } from '@/components/ui/button';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';
import { getPageInfo } from './pageInfo';

/** Zeigt auf jeder Seite eine Hilfe zu Zweck, Ablauf und wichtigen Hinweisen. */
export function PageInfoButton({ pathname }: { pathname?: string } = {}) {
  const [open, setOpen] = useState(false);
  const location = useLocation();
  const info = getPageInfo(pathname ?? location.pathname);

  return (
    <>
      <Button
        variant="ghost"
        size="icon"
        className="size-11 text-lg font-bold"
        aria-label="Hilfe zu dieser Seite"
        title="Hilfe zu dieser Seite"
        onClick={() => setOpen(true)}
      >
        <span aria-hidden="true">?</span>
      </Button>
      <Dialog open={open} onOpenChange={setOpen}>
        <DialogContent className="max-h-[80vh] overflow-y-auto sm:max-w-md">
          <DialogHeader>
            <DialogTitle>{info.title}</DialogTitle>
            <DialogDescription>{info.purpose}</DialogDescription>
          </DialogHeader>
          {info.steps.length > 0 && (
            <section className="space-y-2">
              <h3 className="font-semibold">Wie geht die Seite?</h3>
              <ol className="list-decimal space-y-1 pl-5 text-muted-foreground">
                {info.steps.map((step) => (
                  <li key={step}>{step}</li>
                ))}
              </ol>
            </section>
          )}
          {info.notes && info.notes.length > 0 && (
            <section className="space-y-2">
              <h3 className="font-semibold">Gut zu wissen</h3>
              <ul className="list-disc space-y-1 pl-5 text-muted-foreground">
                {info.notes.map((note) => (
                  <li key={note}>{note}</li>
                ))}
              </ul>
            </section>
          )}
        </DialogContent>
      </Dialog>
    </>
  );
}
