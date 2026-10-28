import { useState } from 'react';
import { useNavigate } from 'react-router';
import { BookOpen, Plus } from 'lucide-react';
import { useCreateFromTicket, useCreateTicket, useOpenTickets, useTicket, type TicketFilter } from '@/api/hooks';
import type { ApiError } from '@/api/problem';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { Badge } from '@/components/ui/badge';
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle, DialogTrigger } from '@/components/ui/dialog';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select';
import { EmptyState } from '@/shared/EmptyState';
import { ErrorNote } from '@/shared/ErrorNote';

const PRIO = { HIGH: 'Hoch', MEDIUM: 'Mittel', LOW: 'Niedrig' } as Record<string, string>;

export default function NewFeaturePage() {
  const [filter, setFilter] = useState<TicketFilter>({});
  const [selected, setSelected] = useState<string>();
  const tickets = useOpenTickets(filter);
  const detail = useTicket(selected);
  const create = useCreateFromTicket();
  const navigate = useNavigate();

  async function start() {
    if (!selected) return;
    const item = await create.mutateAsync(selected);
    navigate(`/items/${item.key}/werkstatt`);
  }

  return (
    <div className="mx-auto max-w-6xl space-y-4">
      <div className="flex items-end justify-between">
        <div>
          <h1 className="text-2xl font-semibold">Neues Feature</h1>
          <p className="text-muted-foreground">Wähle ein offenes JIRA-Ticket. SpecLab legt das Feature an und startet die Werkstatt.</p>
        </div>
        <NewTicketDialog onCreated={(key) => setSelected(key)} />
      </div>

      <div className="flex flex-wrap gap-3">
        <div>
          <Label htmlFor="q">Suche</Label>
          <Input id="q" placeholder="Titel oder Nummer" onChange={(e) => setFilter({ ...filter, q: e.target.value || undefined })} />
        </div>
        <div>
          <Label htmlFor="prio">Priorität</Label>
          <Select onValueChange={(v: string | null) => setFilter({ ...filter, priority: !v || v === 'ALL' ? undefined : v })}>
            <SelectTrigger id="prio" className="w-36"><SelectValue placeholder="Alle" /></SelectTrigger>
            <SelectContent>
              <SelectItem value="ALL">Alle</SelectItem>
              <SelectItem value="HIGH">Hoch</SelectItem>
              <SelectItem value="MEDIUM">Mittel</SelectItem>
              <SelectItem value="LOW">Niedrig</SelectItem>
            </SelectContent>
          </Select>
        </div>
      </div>

      <div className="grid gap-4 md:grid-cols-[1fr_1.2fr]">
        <section aria-label="Offene Tickets" className="space-y-2">
          {tickets.isLoading && <p role="status" className="text-sm text-muted-foreground">Tickets werden geladen …</p>}
          {tickets.error && <ErrorNote error={tickets.error as ApiError} onRetry={() => void tickets.refetch()} />}
          {tickets.data?.length === 0 && <EmptyState title="Keine offenen Tickets" text="Lege ein neues Ticket an." />}
          {tickets.data?.map((t) => (
            <button
              key={t.key}
              type="button"
              onClick={() => setSelected(t.key)}
              aria-pressed={selected === t.key}
              className={`w-full rounded-xl border bg-card p-3 text-left ${selected === t.key ? 'border-primary ring-2 ring-primary/30' : 'border-border hover:border-primary'}`}
            >
              <span className="flex items-center gap-2 text-sm text-muted-foreground">
                {t.key} <Badge variant="secondary">{t.type}</Badge> <Badge variant="outline">{PRIO[t.priority]}</Badge>
              </span>
              <span className="mt-1 block font-medium">{t.title}</span>
            </button>
          ))}
        </section>

        <section aria-label="Ticket-Details" className="rounded-xl border border-border bg-card p-5">
          {selected && detail.isLoading ? (
            <p role="status" className="text-muted-foreground">Ticketdetails werden geladen …</p>
          ) : selected && detail.error ? (
            <ErrorNote error={detail.error as ApiError} onRetry={() => void detail.refetch()} />
          ) : !detail.data ? (
            <p className="text-muted-foreground">Wähle links ein Ticket.</p>
          ) : (
            <div className="space-y-4">
              <h2 className="text-lg font-semibold">{detail.data.ticket.key} · {detail.data.ticket.title}</h2>
              <p className="whitespace-pre-line">{detail.data.ticket.description}</p>
              {detail.data.hint && (
                <div className="rounded-lg border-l-4 border-hint bg-hint-bg p-3 text-sm text-hint">
                  <p className="flex items-center gap-2 font-medium"><BookOpen className="size-4" aria-hidden /> Aus dem Code: {detail.data.hint.title}</p>
                  <p className="mt-1">{detail.data.hint.excerpt}</p>
                  <p className="mt-1 font-mono text-xs">{detail.data.hint.ref}</p>
                </div>
              )}
              <ErrorNote error={create.error as ApiError | null} />
              <Button onClick={start} disabled={create.isPending}>Feature anlegen &amp; Werkstatt starten</Button>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}

function NewTicketDialog({ onCreated }: { onCreated: (key: string) => void }) {
  const [open, setOpen] = useState(false);
  const [form, setForm] = useState({ title: '', type: 'Story', priority: 'MEDIUM', description: '' });
  const create = useCreateTicket();
  const err = create.error as ApiError | null;
  async function save() {
    const t = await create.mutateAsync(form);
    setOpen(false);
    onCreated(t.key);
  }
  return (
    <Dialog open={open} onOpenChange={setOpen}>
      <DialogTrigger render={<Button variant="outline"><Plus className="size-4" aria-hidden /> Neues Ticket anlegen</Button>} />
      <DialogContent>
        <DialogHeader><DialogTitle>Neues Ticket in JIRA</DialogTitle></DialogHeader>
        <div className="space-y-3">
          <div>
            <Label htmlFor="t-title">Titel</Label>
            <Input
              id="t-title"
              value={form.title}
              aria-invalid={!!err?.fields.title}
              aria-describedby="t-title-err"
              onChange={(e) => setForm({ ...form, title: e.target.value })}
            />
            {err?.fields.title && <p id="t-title-err" className="text-sm text-danger">{err.fields.title}</p>}
          </div>
          <div>
            <Label htmlFor="t-desc">Beschreibung</Label>
            <Textarea
              id="t-desc"
              value={form.description}
              onChange={(e) => setForm({ ...form, description: e.target.value })}
            />
          </div>
        </div>
        <DialogFooter><Button onClick={save} disabled={create.isPending}>Ticket anlegen</Button></DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
