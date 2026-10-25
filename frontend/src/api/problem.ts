export class ApiError extends Error {
  constructor(public status: number, public title: string, public detail: string, public fields: Record<string, string> = {}) {
    super(detail);
  }
}

export function toApiError(res: Response, body: unknown): ApiError {
  const b = (body ?? {}) as { title?: string; detail?: string; fields?: Record<string, string> };
  return new ApiError(res.status, b.title ?? 'Fehler', b.detail ?? 'Etwas ist schiefgelaufen. Bitte erneut versuchen.', b.fields ?? {});
}

/** Server message of an API error, or undefined for anything else (network failures, programming errors). */
export function apiDetail(err: unknown): string | undefined {
  return err instanceof ApiError ? err.detail : undefined;
}

/** Message of any thrown Error; used where the UI shows the error text as it is. */
export function errorMessage(err: unknown): string | undefined {
  return err instanceof Error ? err.message : undefined;
}

/** RFC 9457 problem body as the backend sends it; `fields` holds per-field validation messages. */
export type ProblemBody = { title?: string; detail?: string; fields?: Record<string, string> };
