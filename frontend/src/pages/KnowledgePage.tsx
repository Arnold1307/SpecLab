import { useEffect, useState, type FormEvent } from 'react';
import { BookOpen, FileText, Trash2, Upload } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert';
import { useProject } from '@/app/ProjectProvider';
import {
  listKnowledge,
  addKnowledgeText,
  uploadKnowledgeFile,
  deleteKnowledge,
  type KnowledgeView,
} from '@/api/knowledgeApi';

export default function KnowledgePage() {
  const { activeProject } = useProject();
  const projectId = activeProject?.id ?? null;
  const [sources, setSources] = useState<KnowledgeView[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [title, setTitle] = useState('');
  const [content, setContent] = useState('');
  const [file, setFile] = useState<File | null>(null);
  const [saving, setSaving] = useState(false);

  async function load(id: string) {
    setLoading(true);
    setError(null);
    try {
      setSources(await listKnowledge(id));
    } catch (err: any) {
      setError(err?.detail || 'Wissensquellen konnten nicht geladen werden.');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    if (projectId) {
      setSources([]);
      load(projectId);
    }
  }, [projectId]);

  async function handleAddText(e: FormEvent) {
    e.preventDefault();
    if (!projectId) return;
    setSaving(true);
    setError(null);
    try {
      await addKnowledgeText(projectId, { title: title.trim(), content: content.trim() });
      setTitle('');
      setContent('');
      await load(projectId);
    } catch (err: any) {
      setError(err?.detail || 'Die Quelle konnte nicht gespeichert werden.');
    } finally {
      setSaving(false);
    }
  }

  async function handleUpload(e: FormEvent) {
    e.preventDefault();
    if (!projectId || !file) return;
    setSaving(true);
    setError(null);
    try {
      await uploadKnowledgeFile(projectId, file);
      setFile(null);
      await load(projectId);
    } catch (err: any) {
      setError(err?.detail || 'Die Datei konnte nicht hochgeladen werden.');
    } finally {
      setSaving(false);
    }
  }

  async function handleDelete(id: string) {
    if (!projectId) return;
    setError(null);
    try {
      await deleteKnowledge(projectId, id);
      await load(projectId);
    } catch (err: any) {
      setError(err?.detail || 'Die Quelle konnte nicht gelöscht werden.');
    }
  }

  if (!projectId) {
    return (
      <div className="p-6">
        <h1 className="text-xl font-semibold">Wissensbasis</h1>
        <p className="mt-2 text-sm text-muted-foreground">Kein Projekt ausgewählt.</p>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-3xl space-y-6 p-6">
      <header className="space-y-1">
        <h1 className="flex items-center gap-2 text-xl font-semibold">
          <BookOpen className="size-5" aria-hidden /> Wissensbasis
        </h1>
        <p className="text-sm text-muted-foreground">
          Texte und Dokumente zu {activeProject?.name}. Die KI nutzt sie bei der Spec-Erstellung und bei Werkstatt-Fragen.
        </p>
      </header>

      {error && (
        <Alert variant="destructive">
          <AlertTitle>Fehler</AlertTitle>
          <AlertDescription>{error}</AlertDescription>
        </Alert>
      )}

      <section aria-labelledby="kb-new" className="space-y-4 rounded-lg border border-border bg-card p-4">
        <h2 id="kb-new" className="text-sm font-semibold">Text hinzufügen</h2>
        <form onSubmit={handleAddText} className="space-y-3">
          <div className="space-y-1">
            <Label htmlFor="kb-title">Titel</Label>
            <Input id="kb-title" value={title} onChange={(e) => setTitle(e.target.value)} maxLength={200} />
          </div>
          <div className="space-y-1">
            <Label htmlFor="kb-content">Inhalt</Label>
            <Textarea id="kb-content" rows={6} value={content} onChange={(e) => setContent(e.target.value)} />
          </div>
          <Button type="submit" disabled={saving || !title.trim() || !content.trim()}>
            Text speichern
          </Button>
        </form>

        <form onSubmit={handleUpload} className="flex flex-wrap items-end gap-3 border-t border-border pt-4">
          <div className="space-y-1">
            <Label htmlFor="kb-file">Datei (.md oder .txt, max. 200 KB)</Label>
            <Input
              id="kb-file"
              type="file"
              accept=".md,.txt"
              onChange={(e) => setFile(e.target.files?.[0] ?? null)}
            />
          </div>
          <Button type="submit" variant="outline" disabled={saving || !file}>
            <Upload className="size-4" aria-hidden /> Hochladen
          </Button>
        </form>
      </section>

      <section aria-labelledby="kb-list" className="space-y-2">
        <h2 id="kb-list" className="text-sm font-semibold">Quellen</h2>
        {loading && <p className="text-sm text-muted-foreground">Lädt …</p>}
        {!loading && sources.length === 0 && (
          <p className="text-sm text-muted-foreground">
            Noch keine Quellen. Lege einen Text an oder lade eine Datei hoch.
          </p>
        )}
        <ul className="divide-y divide-border rounded-lg border border-border bg-card">
          {sources.map((s) => (
            <li key={s.id} className="flex items-center gap-3 px-4 py-3">
              <FileText className="size-4 text-muted-foreground" aria-hidden />
              <div className="flex-1">
                <div className="text-sm font-medium">{s.title}</div>
                <div className="text-xs text-muted-foreground">
                  {s.kind === 'FILE' ? s.fileName : 'Text'} · {s.sizeChars} Zeichen
                </div>
              </div>
              <Button variant="ghost" size="icon" aria-label={`Löschen: ${s.title}`} onClick={() => handleDelete(s.id)}>
                <Trash2 className="size-4" aria-hidden />
              </Button>
            </li>
          ))}
        </ul>
      </section>
    </div>
  );
}
