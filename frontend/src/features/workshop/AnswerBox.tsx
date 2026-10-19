import { useState } from 'react';
import { Button } from '@/components/ui/button';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';

const MAX = 2000;

export function AnswerBox({
  choices,
  disabled,
  onAnswer,
  recommendedAnswer,
}: {
  choices: string[];
  disabled: boolean;
  onAnswer: (text: string) => void;
  recommendedAnswer?: string | null;
}) {
  const [text, setText] = useState('');
  const tooLong = text.length > MAX;
  return (
    <div className="space-y-3">
      {recommendedAnswer && <Button variant="outline" disabled={disabled} onClick={() => setText(recommendedAnswer)}>Empfohlene Antwort übernehmen &amp; prüfen</Button>}
      <div role="group" aria-label="Antwortvorschläge" className="flex flex-wrap gap-2">
        {choices.map((c) => (
          <Button key={c} variant="outline" disabled={disabled} onClick={() => onAnswer(c)}>
            {c}
          </Button>
        ))}
      </div>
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
