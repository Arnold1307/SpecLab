import { afterEach, describe, expect, it, vi } from 'vitest';
import { createProject } from '@/api/projectApi';
import { ApiError, apiDetail, errorMessage } from '@/api/problem';

describe('error helpers', () => {
  it('apiDetail returns the server detail only for API errors', () => {
    expect(apiDetail(new ApiError(409, 'Konflikt', 'Schlüssel vergeben'))).toBe('Schlüssel vergeben');
    expect(apiDetail(new TypeError('Failed to fetch'))).toBeUndefined();
    expect(apiDetail(undefined)).toBeUndefined();
  });

  it('errorMessage returns the message of any Error and nothing for other values', () => {
    expect(errorMessage(new Error('boom'))).toBe('boom');
    expect(errorMessage('boom')).toBeUndefined();
  });
});

describe('createProject error mapping', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('keeps per-field validation messages from the backend ProblemDetail', async () => {
    const body = { title: 'Eingabe prüfen', detail: 'Ungültige Eingabe', fields: { key: 'Schlüssel ist Pflicht' } };
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify(body), {
      status: 400,
      headers: { 'Content-Type': 'application/problem+json' },
    })));

    const error = await createProject({ key: '', name: 'X', defaultWorkflowTemplate: 'standard-approval' })
      .catch((e: unknown) => e);

    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).fields).toEqual({ key: 'Schlüssel ist Pflicht' });
    expect((error as ApiError).title).toBe('Eingabe prüfen');
  });
});
