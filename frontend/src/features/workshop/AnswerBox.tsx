import { useState, type KeyboardEvent } from 'react';
import { ArrowUp } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';

const MAX = 2000;

/**
 * Eingabe unten im Chat (Composer): Antwortvorschläge als Chips, KI-Empfehlung,
 * freies Textfeld. Enter sendet, Shift+Enter macht eine neue Zeile.
 */
export function AnswerBox({
  choices,
  disabled,
  recommendation,
  onAnswer,
}: {
  choices: string[];
  disabled: boolean;
  recommendation?: string | null;
  onAnswer: (text: string) => void;
}) {
  const [text, setText] = useState('');
  const tooLong = text.length > MAX;
  const canSend = !disabled && text.trim().length > 0 && !tooLong;

  function send() {
    if (!canSend) return;
    onAnswer(text.trim());
    setText('');
  }

  function onKeyDown(e: KeyboardEvent<HTMLTextAreaElement>) {
    // Während IME-Eingabe (z. B. Japanisch) nicht senden.
    if (e.key === 'Enter' && !e.shiftKey && !e.nativeEvent.isComposing) {
      e.preventDefault();
      send();
    }
  }

  return (
    <div className="space-y-2 rounded-2xl border border-border bg-card p-3 shadow-sm">
      {(choices.length > 0 || recommendation) && (
        <div className="flex flex-wrap items-center gap-2">
          {choices.map((c) => (
            <Button key={c} variant="outline" size="sm" className="rounded-full" disabled={disabled} onClick={() => onAnswer(c)}>
              {c}
            </Button>
          ))}
        </div>
      )}
      {recommendation && (
        <div className="flex flex-wrap items-center gap-2 rounded-xl bg-muted p-2 text-sm">
          <span>
            <span className="font-semibold">KI-Empfehlung:</span> {recommendation}
          </span>
          <Button size="sm" variant="outline" disabled={disabled} onClick={() => setText(recommendation)}>
            Empfehlung übernehmen
          </Button>
        </div>
      )}
      <Label htmlFor="own" className="sr-only">
        Eigene Antwort
      </Label>
      <Textarea
        id="own"
        value={text}
        onChange={(e) => setText(e.target.value)}
        onKeyDown={onKeyDown}
        disabled={disabled}
        aria-invalid={tooLong}
        aria-describedby="own-count"
        placeholder="Antwort schreiben … (Enter sendet, Shift+Enter neue Zeile)"
        rows={2}
        className="min-h-12 resize-none border-0 bg-transparent shadow-none focus-visible:ring-0"
      />
      <div className="flex items-center justify-between gap-2">
        <span id="own-count" className={`text-xs ${tooLong ? 'text-danger' : 'text-muted-foreground'}`}>
          {text.length} / {MAX}
        </span>
        <Button size="sm" className="rounded-full" disabled={!canSend} onClick={send}>
          <ArrowUp className="mr-1 size-4" aria-hidden />
          Antwort senden
        </Button>
      </div>
    </div>
  );
}
