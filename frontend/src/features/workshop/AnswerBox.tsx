import { useState } from 'react';
import { Button } from '@/components/ui/button';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';

const MAX = 2000;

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
  return (
    <div className="space-y-3">
      <div role="group" aria-label="Antwortvorschläge" className="flex flex-wrap gap-2">
        {choices.map((c) => (
          <Button key={c} variant="outline" disabled={disabled} onClick={() => onAnswer(c)}>
            {c}
          </Button>
        ))}
      </div>
      {recommendation && (
        <div className="flex flex-wrap items-center gap-2 rounded-md bg-muted p-2 text-sm">
          <span>
            <span className="font-semibold">KI-Empfehlung:</span> {recommendation}
          </span>
          <Button size="sm" variant="outline" disabled={disabled} onClick={() => setText(recommendation)}>
            Empfehlung übernehmen
          </Button>
        </div>
      )}
      <div>
        <Label htmlFor="own">Eigene Antwort</Label>
        <Textarea
          id="own"
          value={text}
          onChange={(e) => setText(e.target.value)}
          disabled={disabled}
          aria-invalid={tooLong}
          aria-describedby="own-count"
          rows={2}
        />
        <div className="mt-1 flex items-center justify-between">
          <span id="own-count" className={`text-xs ${tooLong ? 'text-danger' : 'text-muted-foreground'}`}>
            {text.length} / {MAX}
          </span>
          <Button
            size="sm"
            disabled={disabled || !text.trim() || tooLong}
            onClick={() => {
              onAnswer(text.trim());
              setText('');
            }}
          >
            Antwort senden
          </Button>
        </div>
      </div>
    </div>
  );
}
