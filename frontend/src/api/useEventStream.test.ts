import { renderHook, act } from '@testing-library/react';
import { parseSse, useEventStream } from './useEventStream';

test('parseSse zerlegt Ereignisse und behält unvollständige Reste', () => {
  const { events, rest } = parseSse('event:status\ndata:{"text":"denkt"}\n\nevent:message\ndata:{"a":1}\n\nevent:mes');
  expect(events).toEqual([{ event: 'status', data: { text: 'denkt' } }, { event: 'message', data: { a: 1 } }]);
  expect(rest).toBe('event:mes');
});

function streamResponse(text: string, status = 200) {
  const body = new ReadableStream({ start(c) { c.enqueue(new TextEncoder().encode(text)); c.close(); } });
  return new Response(body, { status, headers: { 'Content-Type': 'text/event-stream' } });
}

test('liefert message und merkt sich den letzten Status', async () => {
  vi.stubGlobal('fetch', vi.fn(async () => streamResponse('event:status\ndata:{"text":"KI denkt nach …"}\n\nevent:message\ndata:{"ok":true}\n\n')));
  const { result } = renderHook(() => useEventStream<{ ok: boolean }>());
  let value: { ok: boolean } | undefined;
  await act(async () => { value = await result.current.run('/api/x'); });
  expect(value).toEqual({ ok: true });
  expect(result.current.running).toBe(false);
});

test('wandelt error-Ereignis und HTTP-409 in ApiError', async () => {
  vi.stubGlobal('fetch', vi.fn(async () => streamResponse('event:error\ndata:{"status":503,"title":"KI","detail":"Der KI-Partner antwortet gerade nicht."}\n\n')));
  const { result } = renderHook(() => useEventStream());
  await act(async () => { await expect(result.current.run('/api/x')).rejects.toMatchObject({ status: 503 }); });
  vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({ status: 409, title: 'x', detail: 'Diese Frage wurde gerade von Lena beantwortet.' }), { status: 409, headers: { 'Content-Type': 'application/problem+json' } })));
  await act(async () => { await expect(result.current.run('/api/x')).rejects.toMatchObject({ detail: 'Diese Frage wurde gerade von Lena beantwortet.' }); });
});
