import { describe, it, expect, vi } from 'vitest';
import { toApiError, ApiError } from './problem';

describe('toApiError', () => {
  it('übernimmt Feldfehler aus ProblemDetail', () => {
    const e = toApiError(new Response(null, { status: 400 }), { title: 'Eingabe prüfen', detail: 'Bitte prüfen.', fields: { title: 'Bitte einen Titel angeben.' } });
    expect(e.status).toBe(400);
    expect(e.fields.title).toBe('Bitte einen Titel angeben.');
    expect(e.message).toBe('Bitte prüfen.');
  });

  it('liefert verständlichen Text bei unbekanntem Fehler', () => {
    const e = toApiError(new Response(null, { status: 500 }), null);
    expect(e.detail).toBe('Etwas ist schiefgelaufen. Bitte erneut versuchen.');
  });
});

describe('API Response Validation', () => {
  it('accepts valid object response', async () => {
    const { unwrap } = await import('./client');
    const mockResponse = {
      data: { key: 'PROJ-123', title: 'Test', stage: 'DRAFT' },
      error: undefined,
      response: new Response(null, { status: 200, ok: true }),
    };

    const result = await unwrap(Promise.resolve(mockResponse));
    expect(result).toEqual({ key: 'PROJ-123', title: 'Test', stage: 'DRAFT' });
  });

  it('rejects null response data', async () => {
    const { unwrap } = await import('./client');
    const mockResponse = {
      data: null,
      error: undefined,
      response: new Response(null, { status: 200, ok: true }),
    };

    try {
      await unwrap(Promise.resolve(mockResponse));
      expect.fail('Should have thrown ApiError');
    } catch (e) {
      expect(e).toBeInstanceOf(ApiError);
      expect((e as ApiError).status).toBe(500);
    }
  });

  it('rejects undefined response data', async () => {
    const { unwrap } = await import('./client');
    const mockResponse = {
      data: undefined,
      error: undefined,
      response: new Response(null, { status: 200, ok: true }),
    };

    try {
      await unwrap(Promise.resolve(mockResponse));
      expect.fail('Should have thrown ApiError');
    } catch (e) {
      expect(e).toBeInstanceOf(ApiError);
      expect((e as ApiError).status).toBe(500);
    }
  });

  it('rejects non-object response data (string)', async () => {
    const { unwrap } = await import('./client');
    const mockResponse = {
      data: 'not an object',
      error: undefined,
      response: new Response(null, { status: 200, ok: true }),
    };

    try {
      await unwrap(Promise.resolve(mockResponse));
      expect.fail('Should have thrown ApiError');
    } catch (e) {
      expect(e).toBeInstanceOf(ApiError);
      expect((e as ApiError).status).toBe(500);
    }
  });

  it('rejects non-object response data (number)', async () => {
    const { unwrap } = await import('./client');
    const mockResponse = {
      data: 42,
      error: undefined,
      response: new Response(null, { status: 200, ok: true }),
    };

    try {
      await unwrap(Promise.resolve(mockResponse));
      expect.fail('Should have thrown ApiError');
    } catch (e) {
      expect(e).toBeInstanceOf(ApiError);
    }
  });

  it('accepts arrays for list responses', async () => {
    const { unwrap } = await import('./client');
    const mockResponse = {
      data: [{ name: 'Col1', cards: [] }],
      error: undefined,
      response: new Response(null, { status: 200, ok: true }),
    };

    const result = await unwrap(Promise.resolve(mockResponse));
    expect(Array.isArray(result)).toBe(true);
  });

  it('throws HTTP error before validation', async () => {
    const { unwrap } = await import('./client');
    const mockResponse = {
      data: undefined,
      error: { detail: 'Not found' },
      response: new Response(null, { status: 404, ok: false }),
    };

    try {
      await unwrap(Promise.resolve(mockResponse));
      expect.fail('Should have thrown ApiError');
    } catch (e) {
      expect(e).toBeInstanceOf(ApiError);
      expect((e as ApiError).status).toBe(404);
    }
  });
});
