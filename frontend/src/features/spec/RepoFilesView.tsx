import { useState } from 'react';
import { FileText } from 'lucide-react';
import type { RepoFile } from '@/api/types';

export function RepoFilesView({ files }: { files: RepoFile[] }) {
  const [active, setActive] = useState(0);
  if (files.length === 0) return null;
  return (
    <div className="grid gap-3 rounded-xl border border-border bg-card p-4 md:grid-cols-[18rem_1fr]">
      <ul aria-label="Dateien im Spec-Export" className="space-y-1 text-sm">
        {files.map((f, i) => (
          <li key={f.path}>
            <button
              type="button"
              onClick={() => setActive(i)}
              aria-pressed={i === active}
              className={`flex w-full items-center gap-2 rounded px-2 py-1 text-left font-mono text-xs ${
                i === active ? 'bg-secondary' : 'hover:bg-muted'
              }`}
            >
              <FileText className="size-3 shrink-0" aria-hidden />
              {f.path}
            </button>
          </li>
        ))}
      </ul>
      <pre
        aria-label={`Inhalt von ${files[active].path}`}
        className="overflow-auto whitespace-pre-wrap rounded bg-muted p-3 font-mono text-xs"
      >
        {files[active].content}
      </pre>
    </div>
  );
}
