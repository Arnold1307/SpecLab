export class ApiError extends Error {
  constructor(public status: number, public title: string, public detail: string, public fields: Record<string, string> = {}) {
    super(detail);
  }
}

export function toApiError(res: Response, body: unknown): ApiError {
  const b = (body ?? {}) as { title?: string; detail?: string; fields?: Record<string, string> };
  return new ApiError(res.status, b.title ?? 'Fehler', b.detail ?? 'Etwas ist schiefgelaufen. Bitte erneut versuchen.', b.fields ?? {});
}
