import { afterEach, describe, expect, it, vi } from 'vitest';
import { setDependencies } from './specPlanApi';

afterEach(() => vi.unstubAllGlobals());

const respond = (status: number, body: unknown) =>
  vi.stubGlobal('fetch', vi.fn(async () => new Response(body === null ? null : JSON.stringify(body), { status })));

describe('setDependencies', () => {
  it('surfaces the server detail on a rejected change', async () => {
    respond(422, { title: 'Regel verletzt', detail: 'Zirkuläre Abhängigkeit zwischen Anforderungen.' });
    await expect(setDependencies('v1', 'r1', ['k2'])).rejects.toThrow('Zirkuläre Abhängigkeit zwischen Anforderungen.');
  });

  it('falls back to a generic message without a problem body', async () => {
    respond(500, null);
    await expect(setDependencies('v1', 'r1', [])).rejects.toThrow('Abhängigkeiten fehlgeschlagen (HTTP 500)');
  });
});
