import { useCallback, useState } from 'react';
import { getPersonaId } from '@/app/PersonaProvider';
import { ApiError, toApiError } from './problem';

export type SseEvent = { event: string; data: unknown };

export function parseSse(buffer: string): { events: SseEvent[]; rest: string } {
  const parts = buffer.split('\n\n');
  const rest = parts.pop() ?? '';
  const events = parts.filter((p) => p.trim()).map((block) => {
    let event = 'message';
    const data: string[] = [];
    for (const line of block.split('\n')) {
      if (line.startsWith('event:')) event = line.slice(6).trim();
      else if (line.startsWith('data:')) data.push(line.slice(5));
    }
    const raw = data.join('\n');
    let parsed: unknown = raw;
    try { parsed = JSON.parse(raw); } catch { /* Klartext */ }
    return { event, data: parsed };
  });
  return { events, rest };
}

export function useEventStream<T>() {
  const [status, setStatus] = useState<string | null>(null);
  const [running, setRunning] = useState(false);
  const [error, setError] = useState<ApiError | null>(null);

  const run = useCallback(async (url: string, body?: unknown): Promise<T> => {
    setRunning(true); setError(null); setStatus('Verbinde …');
    try {
      const res = await fetch(url, {
        method: 'POST',
        headers: { 'X-Persona': getPersonaId(), 'Content-Type': 'application/json', Accept: 'text/event-stream, application/problem+json' },
        body: body === undefined ? undefined : JSON.stringify(body),
      });
      if (!res.ok || !res.body) {
        let problem: unknown = null;
        try { problem = await res.json(); } catch { /* leer */ }
        throw toApiError(res, problem);
      }
      const reader = res.body.getReader();
      const decoder = new TextDecoder();
      let buffer = '';
      for (;;) {
        const { value, done } = await reader.read();
        if (value) buffer += decoder.decode(value, { stream: true });
        const { events, rest } = parseSse(buffer.replace(/\r\n/g, '\n'));
        buffer = rest;
        for (const e of events) {
          if (e.event === 'status' && typeof e.data === 'object' && e.data !== null && 'text' in e.data) {
            setStatus((e.data as { text: string }).text);
          }
          if (e.event === 'message') return e.data as T;
          if (e.event === 'error' && typeof e.data === 'object' && e.data !== null && 'status' in e.data) {
            throw toApiError(new Response(null, { status: (e.data as { status: number }).status }), e.data);
          }
        }
        if (done) throw new ApiError(0, 'Verbindung unterbrochen', 'Die Verbindung wurde unterbrochen. Deine Antworten sind gespeichert – bitte erneut versuchen.');
      }
    } catch (e) {
      const err = e instanceof ApiError ? e
        : new ApiError(0, 'Verbindung unterbrochen', 'Die Verbindung wurde unterbrochen. Deine Antworten sind gespeichert – bitte erneut versuchen.');
      setError(err);
      throw err;
    } finally {
      setRunning(false); setStatus(null);
    }
  }, []);

  return { run, status, running, error };
}
