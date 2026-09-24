import { useState } from 'react';
import { MessageSquarePlus } from 'lucide-react';
import type { CommentView } from '@/api/types';
import { Button } from '@/components/ui/button';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';

export function CommentThread({
  anchorId,
  label,
  comments,
  canComment,
  onAdd,
  onResolve,
}: {
  anchorId: string;
  label: string;
  comments: CommentView[];
  canComment: boolean;
  onAdd: (text: string) => Promise<unknown>;
  onResolve: (id: string) => Promise<unknown>;
}) {
  const [open, setOpen] = useState(false);
  const [text, setText] = useState('');
  const mine = comments.filter((c) => c.anchorId === anchorId);
  return (
    <div className="text-sm">
      {mine.map((c) => (
        <div key={c.id} className={`mt-1 rounded bg-secondary p-2 ${c.resolved ? 'opacity-60' : ''}`}>
          <strong>{c.personaName}:</strong> {c.text}
          {c.resolved ? (
            <span className="ml-2 text-xs">(erledigt)</span>
          ) : (
            <Button size="sm" variant="link" onClick={() => onResolve(c.id)}>
              Als erledigt markieren
            </Button>
          )}
        </div>
      ))}
      {canComment && !open && (
        <Button
          size="sm"
          variant="ghost"
          onClick={() => setOpen(true)}
          aria-label={`${label} kommentieren`}
        >
          <MessageSquarePlus className="size-4" aria-hidden /> Kommentieren
        </Button>
      )}
      {open && (
        <div className="mt-1 space-y-1">
          <Label htmlFor={`c-${anchorId}`}>Kommentar zu {label}</Label>
          <Textarea
            id={`c-${anchorId}`}
            value={text}
            onChange={(e) => setText(e.target.value)}
            rows={2}
            maxLength={2000}
          />
          <div className="flex gap-2">
            <Button
              size="sm"
              disabled={!text.trim()}
              onClick={async () => {
                await onAdd(text.trim());
                setText('');
                setOpen(false);
              }}
            >
              Senden
            </Button>
            <Button size="sm" variant="ghost" onClick={() => setOpen(false)}>
              Abbrechen
            </Button>
          </div>
        </div>
      )}
    </div>
  );
}
